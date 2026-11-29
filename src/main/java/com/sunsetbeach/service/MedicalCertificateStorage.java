package com.sunsetbeach.service;

import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * The files of medical certificates: what is accepted, and where it lies on disk
 * ({@code {uploads}/medical-certificates/{certificateId}/{random name}}). Health data, so nothing here is ever
 * under a public path - {@code /uploads/**} only reaches room photos - and the only way out is
 * {@link #resolve}, behind the authenticated download.
 *
 * <p>The type is decided by the file's first bytes alone, never by its name or the content type the client
 * sent. The original name is kept in the database only, so no message or log line here repeats it: a name can
 * carry a diagnosis.
 */
@Component
public class MedicalCertificateStorage {

    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    public static final int MAX_FILES_PER_UPLOAD = 5;
    private static final int MAX_NAME_LENGTH = 150;
    private static final String FIELD = "files";
    private static final String DIRECTORY = "medical-certificates";

    private static final Logger log = LoggerFactory.getLogger(MedicalCertificateStorage.class);

    /** A file that passed the checks, not yet written. */
    public record AcceptedFile(byte[] bytes, String contentType, String extension, String originalName) {}

    private final ImageUploadValidator imageUploadValidator;
    private final Path root;

    public MedicalCertificateStorage(ImageUploadValidator imageUploadValidator, @Value("${app.uploads.root}") String uploadsRoot) {
        this.imageUploadValidator = imageUploadValidator;
        this.root = Path.of(uploadsRoot).toAbsolutePath().normalize().resolve(DIRECTORY);
    }

    /** The parts that are files: a form sent with no file chosen carries one empty, unnamed part. */
    public List<MultipartFile> chosen(List<MultipartFile> files) {
        if (files == null) {
            return List.of();
        }
        return files.stream()
                .filter(f -> !(f.isEmpty() && (f.getOriginalFilename() == null || f.getOriginalFilename().isEmpty())))
                .toList();
    }

    /** Checks every file before any is written; the first one that fails refuses the whole request. */
    public List<AcceptedFile> accept(List<MultipartFile> files) {
        if (files.size() > MAX_FILES_PER_UPLOAD) {
            throw ValidationException.field(FIELD, "At most " + MAX_FILES_PER_UPLOAD + " files can be uploaded at once");
        }
        List<AcceptedFile> accepted = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            String which = files.size() == 1 ? "The file" : "File " + (i + 1) + " of " + files.size();
            if (file.getSize() > MAX_FILE_BYTES) {
                throw ValidationException.field(FIELD, which + " is larger than 10 MB");
            }
            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException e) {
                throw new IllegalStateException("Could not read uploaded file", e);
            }
            if (bytes.length == 0) {
                throw ValidationException.field(FIELD, which + " is empty");
            }
            Kind kind = Kind.of(bytes);
            if (kind == null) {
                throw ValidationException.field(FIELD, which + " is not a PDF, JPEG or PNG");
            }
            accepted.add(new AcceptedFile(bytes, kind.contentType, kind.extension, safeName(file.getOriginalFilename(), kind)));
        }
        return accepted;
    }

    /** Writes one file under a random name and returns that name. */
    public String write(String certificateId, AcceptedFile file) {
        String storedName = imageUploadValidator.randomFilename(file.extension());
        Path dir = directory(certificateId);
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(storedName), file.bytes());
        } catch (IOException e) {
            // A half-written file must not stay behind.
            delete(certificateId, storedName);
            throw new IllegalStateException("Could not write uploaded file", e);
        }
        return storedName;
    }

    /**
     * The file {@code storedName} of a certificate. Both come from the database, and the path must still stay
     * inside that certificate's own directory.
     */
    public Resource resolve(String certificateId, String storedName) {
        Path dir = directory(certificateId);
        Path file = dir.resolve(storedName).normalize();
        if (!file.startsWith(dir) || file.equals(dir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("File not found");
        }
        try {
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new NotFoundException("File not found");
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new NotFoundException("File not found");
        }
    }

    /** Removes one file and, when that leaves its directory empty, the directory. Best effort: a failure is logged. */
    public void delete(String certificateId, String storedName) {
        Path dir = directory(certificateId);
        Path file = dir.resolve(storedName).normalize();
        if (!file.startsWith(dir) || file.equals(dir)) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete a file of medical certificate {}: {}", certificateId, e.getClass().getSimpleName());
            return;
        }
        try {
            Files.delete(dir);
        } catch (DirectoryNotEmptyException | NoSuchFileException expected) {
            // Other files are still there, or it is already gone.
        } catch (IOException e) {
            log.warn("Could not remove the directory of medical certificate {}: {}", certificateId, e.getClass().getSimpleName());
        }
    }

    private Path directory(String certificateId) {
        Path dir = root.resolve(certificateId).normalize();
        if (!root.equals(dir.getParent())) {
            throw new NotFoundException("File not found");
        }
        return dir;
    }

    /**
     * The name as it will be offered on download: no path, no control or invisible formatting characters (a
     * right-to-left override can disguise an extension), not too long, and ending in the extension of what the
     * file really is.
     */
    static String safeName(String uploaded, Kind kind) {
        String name = uploaded == null ? "" : uploaded;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        StringBuilder clean = new StringBuilder();
        name.codePoints()
                .filter(c -> !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && c != '"'
                        && Character.getType(c) != Character.SURROGATE)
                .forEach(clean::appendCodePoint);
        name = clean.toString().strip();
        while (name.startsWith(".")) {
            name = name.substring(1).strip();
        }
        String suffix = kind.matchingSuffix(name);
        String base = suffix == null ? name : name.substring(0, name.length() - suffix.length());
        if (suffix == null) {
            suffix = kind.extension;
        }
        if (base.isEmpty()) {
            base = "certificate";
        }
        int room = MAX_NAME_LENGTH - suffix.length();
        if (base.codePointCount(0, base.length()) > room) {
            base = base.substring(0, base.offsetByCodePoints(0, room));
        }
        return base + suffix;
    }

    /** The three accepted formats, told apart by their first bytes. */
    enum Kind {
        PDF("application/pdf", ".pdf", "%PDF-".getBytes(StandardCharsets.US_ASCII), List.of(".pdf")),
        JPEG("image/jpeg", ".jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, List.of(".jpg", ".jpeg")),
        PNG("image/png", ".png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, List.of(".png"));

        final String contentType;
        final String extension;
        private final byte[] signature;
        private final List<String> suffixes;

        Kind(String contentType, String extension, byte[] signature, List<String> suffixes) {
            this.contentType = contentType;
            this.extension = extension;
            this.signature = signature;
            this.suffixes = suffixes;
        }

        static Kind of(byte[] bytes) {
            for (Kind kind : values()) {
                if (bytes.length >= kind.signature.length
                        && java.util.Arrays.equals(bytes, 0, kind.signature.length, kind.signature, 0, kind.signature.length)) {
                    return kind;
                }
            }
            return null;
        }

        /** The suffix of {@code name} (as typed) that already says this format, or null. */
        String matchingSuffix(String name) {
            String lower = name.toLowerCase(Locale.ROOT);
            return suffixes.stream()
                    .filter(lower::endsWith)
                    .findFirst()
                    .map(s -> name.substring(name.length() - s.length()))
                    .orElse(null);
        }
    }
}
