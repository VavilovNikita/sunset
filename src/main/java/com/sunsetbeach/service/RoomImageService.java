package com.sunsetbeach.service;

import com.sunsetbeach.error.NotFoundException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;

/**
 * Serves files written by {@code RoomService.uploadImages} under
 * {@code UPLOADS_ROOT/rooms/{roomId}/...}. Mirrors static serving of the Next.js app's
 * public/uploads/rooms/{id}/ folder - doesn't check whether {@code roomId} still exists as a
 * Room row, only that the resolved file exists under that room's own upload directory.
 */
@Service
public class RoomImageService {

    private final Path roomsRoot;
    private final Path menuRoot;

    public RoomImageService(@Value("${app.uploads.root}") String uploadsRoot) {
        Path root = Path.of(uploadsRoot).toAbsolutePath().normalize();
        this.roomsRoot = root.resolve("rooms");
        this.menuRoot = root.resolve("menu");
    }

    /** A menu item's photo: {@code UPLOADS_ROOT/menu/{itemId}/{filename}}, same containment rules. */
    public Resource resolveMenu(String itemId, String filename) {
        return resolve(menuRoot, itemId, filename);
    }

    public Resource resolve(String roomId, String filename) {
        return resolve(roomsRoot, roomId, filename);
    }

    private Resource resolve(Path roomsRoot, String roomId, String filename) {
        // Path variables can carry an encoded ".." or absolute path; reject any segment
        // separator outright before even touching the filesystem.
        if (containsSeparator(roomId) || containsSeparator(filename)) {
            throw new NotFoundException("Not found");
        }

        Path roomDir = roomsRoot.resolve(roomId).normalize();
        if (!roomDir.startsWith(roomsRoot)) {
            throw new NotFoundException("Not found");
        }

        Path file = roomDir.resolve(filename).normalize();
        if (!file.startsWith(roomDir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("Not found");
        }

        try {
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new NotFoundException("Not found");
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new NotFoundException("Not found");
        }
    }

    private static boolean containsSeparator(String segment) {
        return segment.contains("/") || segment.contains("\\");
    }
}
