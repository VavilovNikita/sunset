package com.sunsetbeach.service;

import com.sunsetbeach.error.BadRequestException;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * "Photo from a link": checks the link ({@link RemoteImageGuard}), fetches it with one 10 s deadline
 * and an 8 MB cap ({@link RemoteImageTransport}) and sniffs the bytes ({@link ImageUploadValidator}).
 * What the remote server said is never put into an error - details go to the log.
 */
@Component
public class RemoteImageDownloader {

    private static final Logger log = LoggerFactory.getLogger(RemoteImageDownloader.class);
    private static final String FAILED = "The image could not be downloaded";

    private final RemoteImageGuard guard;
    private final RemoteImageTransport transport;
    private final ImageUploadValidator validator;
    private final long deadlineMillis;

    public RemoteImageDownloader(
            RemoteImageGuard guard,
            RemoteImageTransport transport,
            ImageUploadValidator validator,
            @Value("${app.menu-images.deadline-ms:10000}") long deadlineMillis) {
        this.guard = guard;
        this.transport = transport;
        this.validator = validator;
        this.deadlineMillis = deadlineMillis;
    }

    public ImageUploadValidator.ValidatedImage download(String link) {
        RemoteImageGuard.Target target = guard.check(link);
        RemoteImageTransport.Response response;
        try {
            response = transport.get(target, deadlineMillis, ImageUploadValidator.MAX_FILE_BYTES);
        } catch (IOException | RuntimeException e) {
            log.warn("Menu photo from {} failed: {}", target.host(), e.getClass().getSimpleName());
            throw new BadRequestException(FAILED);
        }
        if (response.tooLarge()) {
            throw new BadRequestException("The image is over the 8MB limit");
        }
        if (response.status() < 200 || response.status() >= 300 || response.body() == null) {
            log.warn("Menu photo from {} answered HTTP {}", target.host(), response.status());
            throw new BadRequestException(FAILED);
        }
        return validator.validate(response.body(), "The image");
    }
}
