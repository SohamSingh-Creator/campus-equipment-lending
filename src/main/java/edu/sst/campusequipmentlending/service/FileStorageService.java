package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.exception.BadRequestException;
import edu.sst.campusequipmentlending.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final byte[] PNG_MAGIC = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG_MAGIC = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private final Path uploadDir;
    private final long maxBytes;

    public FileStorageService(
            @Value("${app.upload.dir:./uploads}") String uploadDir,
            @Value("${app.upload.max-bytes:5242880}") long maxBytes
    ) {
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
    }

    public StoredImage storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Image file must not be empty");
        }
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("Image file must not exceed " + maxBytes + " bytes");
        }

        String contentType = file.getContentType();
        String extension = detectImageExtension(file, contentType);

        try {
            Files.createDirectories(uploadDir);
            String filename = UUID.randomUUID() + extension;
            Path target = resolveSafe(filename);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            String normalizedContentType = ".png".equals(extension) ? "image/png" : "image/jpeg";
            return new StoredImage(filename, normalizedContentType);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded image", ex);
        }
    }

    public Resource loadImage(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new ResourceNotFoundException("Equipment image not found");
        }
        Path filePath = resolveSafe(filename);
        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("Equipment image not found");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Equipment image not found");
        }
    }

    public void deleteQuietly(String filename) {
        if (filename == null || filename.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolveSafe(filename));
        } catch (IOException | BadRequestException ignored) {
            // Best-effort cleanup of replaced files
        }
    }

    private String detectImageExtension(MultipartFile file, String contentType) {
        byte[] header = new byte[8];
        int bytesRead;
        try (InputStream in = file.getInputStream()) {
            bytesRead = in.read(header);
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded file");
        }

        boolean isPng = bytesRead >= PNG_MAGIC.length && startsWith(header, PNG_MAGIC);
        boolean isJpeg = bytesRead >= JPEG_MAGIC.length && startsWith(header, JPEG_MAGIC);

        if (isPng && (contentType == null || contentType.equalsIgnoreCase("image/png"))) {
            return ".png";
        }
        if (isJpeg && (contentType == null
                || contentType.equalsIgnoreCase("image/jpeg")
                || contentType.equalsIgnoreCase("image/jpg"))) {
            return ".jpg";
        }
        throw new BadRequestException("Only valid PNG and JPEG image files are allowed");
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private Path resolveSafe(String filename) {
        Path resolved = uploadDir.resolve(filename).normalize();
        if (!resolved.startsWith(uploadDir)) {
            throw new BadRequestException("Invalid file path");
        }
        return resolved;
    }

    public record StoredImage(String filename, String contentType) {
    }
}
