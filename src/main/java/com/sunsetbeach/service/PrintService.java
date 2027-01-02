package com.sunsetbeach.service;

import com.sunsetbeach.entity.PrintJobEntity;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.entity.PrinterEntity;
import com.sunsetbeach.model.PrintDocumentType;
import com.sunsetbeach.model.PrintJobStatus;
import com.sunsetbeach.model.PrinterDepartment;
import com.sunsetbeach.repository.PrintJobRepository;
import com.sunsetbeach.repository.PrinterRepository;
import com.sunsetbeach.service.PrinterClient.PrinterUnreachableException;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The durable print-job queue: every document is written to {@code PrintJob} before delivery is
 * attempted, so a dead/offline/hung printer never silently loses a job and never blocks the
 * order/shift operation that triggered it - the same fail-open contract as {@link EmailService},
 * with a persisted queue and background retry on top instead of a bare try/catch.
 *
 * <p>Documents that are a side effect of a POS/shift action (kitchen/bar tickets, void tickets,
 * guest receipts, the Z-report) go through {@link #queue}: the job is written in the caller's
 * transaction and the first delivery attempt runs on a background thread once that transaction
 * commits. Attempting it in the request thread made every send/void/close wait out the printer's
 * connect timeout (2s) whenever a printer was unreachable. It also means a rolled-back operation
 * no longer prints anything. A print the person is explicitly waiting on (pre-bill, test page,
 * manual retry) still goes through {@link #queueAndAttempt}, whose response reports the outcome.
 */
@Service
public class PrintService {

    private static final Logger log = LoggerFactory.getLogger(PrintService.class);

    private final PrinterRepository printerRepository;
    private final PrintJobRepository printJobRepository;
    private final PrinterClient printerClient;
    private final Clock clock;
    private final int maxAttempts;
    private final boolean deliverInBackground;
    private final TransactionTemplate deliveryTransaction;
    // One thread: tickets reach a printer in the order they were queued.
    private final ExecutorService deliveryExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "print-delivery");
        t.setDaemon(true);
        return t;
    });

    public PrintService(
            PrinterRepository printerRepository,
            PrintJobRepository printJobRepository,
            PrinterClient printerClient,
            PlatformTransactionManager transactionManager,
            Clock clock,
            @Value("${app.printing.max-attempts:5}") int maxAttempts,
            @Value("${app.printing.deliver-in-background:true}") boolean deliverInBackground) {
        this.printerRepository = printerRepository;
        this.printJobRepository = printJobRepository;
        this.printerClient = printerClient;
        this.deliveryTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.deliverInBackground = deliverInBackground;
    }

    @PreDestroy
    void shutDownDelivery() {
        deliveryExecutor.shutdown();
    }

    public Optional<PrinterEntity> findActivePrinter(PrinterDepartment department) {
        return printerRepository.findByDepartmentAndIsActiveTrue(department);
    }

    /** Enqueues the job and attempts delivery once, immediately, in the caller's thread/transaction. Never throws. */
    @Transactional
    public PrintJobEntity queueAndAttempt(
            PrinterEntity printer, PrintDocumentType documentType, String summary, byte[] payload) {
        return attemptAutomatic(insert(printer, documentType, summary, payload), printer, new HashMap<>());
    }

    /**
     * Enqueues the job in the caller's transaction and returns at once; the first delivery attempt
     * runs on the {@code print-delivery} thread after that transaction commits (see the class
     * javadoc). With {@code app.printing.deliver-in-background=false} it attempts inline instead,
     * which only tests that assert on the delivery outcome inside a rolled-back transaction use.
     */
    @Transactional
    public PrintJobEntity queue(PrinterEntity printer, PrintDocumentType documentType, String summary, byte[] payload) {
        PrintJobEntity job = insert(printer, documentType, summary, payload);
        if (!deliverInBackground) {
            return attemptAutomatic(job, printer, new HashMap<>());
        }
        String jobId = job.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deliveryExecutor.execute(() -> deliverQueued(jobId));
            }
        });
        return job;
    }

    private PrintJobEntity insert(PrinterEntity printer, PrintDocumentType documentType, String summary, byte[] payload) {
        PrintJobEntity job = new PrintJobEntity();
        job.setPrinterId(printer.getId());
        job.setDocumentType(documentType);
        job.setSummary(summary);
        job.setPayload(payload);
        return printJobRepository.saveAndFlush(job);
    }

    private void deliverQueued(String jobId) {
        try {
            deliveryTransaction.executeWithoutResult(status -> attemptIfStillPending(jobId, new HashMap<>()));
        } catch (Exception e) {
            log.error("Background delivery of PrintJob {} failed; the retry sweep will pick it up", jobId, e);
        }
    }

    /**
     * Locks the job and attempts it only if the other automatic path hasn't already. {@code unreachable} is the printers
     * that did not answer earlier in the same run.
     */
    private void attemptIfStillPending(String jobId, Map<String, PrinterUnreachableException> unreachable) {
        printJobRepository.findByIdForUpdate(jobId).ifPresent(job -> {
            if (job.getStatus() != PrintJobStatus.PENDING || job.getAttempts() >= maxAttempts) {
                return;
            }
            printerRepository
                    .findById(job.getPrinterId())
                    .ifPresentOrElse(
                            printer -> attemptAutomatic(job, printer, unreachable),
                            () -> log.warn("PrintJob {} references missing printer {}", job.getId(), job.getPrinterId()));
        });
    }

    /**
     * {@code POST /print-jobs/{id}/retry} - a human asking for a retry overrides the automatic
     * attempt ceiling. A job that was still waiting keeps its remaining automatic attempts when the printer does
     * not answer: pressing Retry must not take it out of the queue that would have printed it.
     */
    @Transactional
    public PrintJobEntity retryManually(PrintJobEntity job, PrinterEntity printer) {
        boolean wasWaiting = job.getStatus() == PrintJobStatus.PENDING;
        job.setAttempts(job.getAttempts() + 1);
        job.setLastAttemptAt(TimestampFormat.nowUtc(clock));
        try {
            printerClient.send(printer.getHost(), printer.getPort(), job.getPayload());
            markSent(job);
        } catch (Exception e) {
            if (wasWaiting && job.getAttempts() < maxAttempts) {
                job.setLastError(describe(e));
            } else {
                markFailed(job, e);
            }
        }
        return printJobRepository.saveAndFlush(job);
    }

    /**
     * On success -> {@code SENT}. On failure, stays {@code PENDING} (eligible for the next
     * background sweep) until {@code maxAttempts} is reached, then becomes {@code FAILED}. A
     * printer already in {@code unreachable} is not connected to again: the attempt counts as
     * failed for the same reason, without waiting out the connect timeout for every document.
     */
    private PrintJobEntity attemptAutomatic(
            PrintJobEntity job, PrinterEntity printer, Map<String, PrinterUnreachableException> unreachable) {
        job.setAttempts(job.getAttempts() + 1);
        job.setLastAttemptAt(TimestampFormat.nowUtc(clock));
        try {
            PrinterUnreachableException silent = unreachable.get(printer.getId());
            if (silent != null) {
                throw silent;
            }
            printerClient.send(printer.getHost(), printer.getPort(), job.getPayload());
            markSent(job);
        } catch (Exception e) {
            if (e instanceof PrinterUnreachableException silent) {
                unreachable.put(printer.getId(), silent);
            }
            if (job.getAttempts() >= maxAttempts) {
                markFailed(job, e);
            } else {
                job.setStatus(PrintJobStatus.PENDING);
                job.setLastError(describe(e));
            }
        }
        return printJobRepository.saveAndFlush(job);
    }

    private static void markSent(PrintJobEntity job) {
        job.setStatus(PrintJobStatus.SENT);
        job.setLastError(null);
    }

    private static void markFailed(PrintJobEntity job, Exception e) {
        job.setStatus(PrintJobStatus.FAILED);
        job.setLastError(describe(e));
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : e.getClass().getSimpleName();
    }

    /**
     * Background retry sweep for jobs still {@code PENDING} and under the attempt budget - the
     * other half of the fail-open contract: a printer that comes back online eventually gets its
     * backlog delivered without a human touching {@code POST /print-jobs/{id}/retry}.
     *
     * <p>Not {@code @Transactional}: each job has its own transaction. In one for the whole run the
     * outcome of every document was written only at the end - over a minute later with a dead printer
     * and a backlog - and a restart in between printed everything already printed once more.
     */
    @Scheduled(fixedDelayString = "${app.printing.retry-interval-ms:60000}")
    public void retryPendingJobs() {
        Map<String, PrinterUnreachableException> unreachable = new HashMap<>();
        for (String jobId : printJobRepository.findIdsToRetry(PrintJobStatus.PENDING, maxAttempts)) {
            try {
                deliveryTransaction.executeWithoutResult(status -> attemptIfStillPending(jobId, unreachable));
            } catch (Exception e) {
                log.error("Retry of PrintJob {} failed; the others go on, this one is tried again next time", jobId, e);
            }
        }
    }
}
