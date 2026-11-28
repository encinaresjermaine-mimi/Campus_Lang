package campus_lostlink.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Service responsible for validating, storing, and deleting uploaded item photos.
 *
 * OOP Principle: Encapsulation — hides file-system resolution, magic-byte inspection,
 * and path-traversal protection behind clean store() and delete() methods.
 */
@Service
public class PhotoStorageService {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024; // 5 MB

    private final Path uploadDirectory;

    public PhotoStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.uploadDirectory = resolveUploadDirectory(uploadDir);
    }

    /**
     * Resolves the uploads folder consistently whether the application is launched
     * from the project root (Campus_LostLink) or from the backend subfolder (Campus_LostLink/backend).
     */
    public static Path resolveUploadDirectory(String configuredDir) {
        Path directPath = Paths.get(configuredDir).toAbsolutePath().normalize();
        Path backendSubPath = Paths.get("backend", configuredDir).toAbsolutePath().normalize();

        if (Files.isDirectory(backendSubPath)) {
            return backendSubPath;
        }
        return directPath;
    }

    public Path getUploadDirectory() {
        return uploadDirectory;
    }

    /**
     * Validates and stores an uploaded image file.
     *
     * @param file the uploaded MultipartFile
     * @return the relative URL path (e.g., "/uploads/uuid.jpg")
     * @throws IOException if saving fails
     */
    public String store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No photo was provided.");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Photo must be under 5 MB.");
        }

        // Determine extension from content type and original filename, and verify file header bytes
        String extension = validateAndResolveExtension(file);

        Files.createDirectories(uploadDirectory);

        String fileName = UUID.randomUUID() + extension;
        Path destination = uploadDirectory.resolve(fileName).normalize();

        if (!destination.startsWith(uploadDirectory)) {
            throw new IllegalArgumentException("Invalid file destination path.");
        }

        try (InputStream input = file.getInputStream()) {
            Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
        }

        return "/uploads/" + fileName;
    }

    /**
     * Safely deletes a previously stored photo if it exists in the upload directory.
     */
    public void deletePhotoIfPresent(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return;
        }

        String fileName;
        if (imagePath.startsWith("/uploads/")) {
            fileName = imagePath.substring("/uploads/".length());
        } else if (imagePath.startsWith("uploads/")) {
            fileName = imagePath.substring("uploads/".length());
        } else {
            return;
        }

        if (fileName.isBlank()
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.equals(".")
                || fileName.equals("..")) {
            return;
        }

        Path photoPath = uploadDirectory.resolve(fileName).normalize();
        if (!photoPath.startsWith(uploadDirectory)) {
            return;
        }

        try {
            Files.deleteIfExists(photoPath);
        } catch (IOException error) {
            System.err.println("Warning: Could not delete photo file: " + photoPath);
        }
    }

    /**
     * Validates MIME content type, file extension, and magic-byte image headers.
     */
    private String validateAndResolveExtension(MultipartFile file) throws IOException {
        String contentType = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT).trim()
                : "";
        String originalName = file.getOriginalFilename() != null
                ? file.getOriginalFilename().toLowerCase(Locale.ROOT).trim()
                : "";

        // Read first 12 bytes to inspect image magic bytes
        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream is = file.getInputStream()) {
            bytesRead = is.read(header);
        }

        if (bytesRead < 4) {
            throw new IllegalArgumentException("The uploaded photo file is empty or corrupted.");
        }

        // Check magic bytes:
        // JPEG: FF D8 FF
        boolean isJpegHeader = (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF;

        // PNG: 89 50 4E 47
        boolean isPngHeader = (header[0] & 0xFF) == 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47;

        // WebP: "RIFF" .... "WEBP"
        boolean isWebpHeader = bytesRead >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';

        if (isJpegHeader && (contentType.equals("image/jpeg") || contentType.equals("image/jpg")
                || originalName.endsWith(".jpg") || originalName.endsWith(".jpeg"))) {
            return ".jpg";
        }
        if (isPngHeader && (contentType.equals("image/png") || originalName.endsWith(".png"))) {
            return ".png";
        }
        if (isWebpHeader && (contentType.equals("image/webp") || originalName.endsWith(".webp"))) {
            return ".webp";
        }

        // Also allow if magic bytes match JPEG/PNG/WebP even when browser sends generic content-type
        if (isJpegHeader && !contentType.startsWith("text/") && !contentType.contains("pdf")) {
            return ".jpg";
        }
        if (isPngHeader && !contentType.startsWith("text/") && !contentType.contains("pdf")) {
            return ".png";
        }
        if (isWebpHeader && !contentType.startsWith("text/") && !contentType.contains("pdf")) {
            return ".webp";
        }

        throw new IllegalArgumentException("Only valid JPG, JPEG, PNG, and WebP photos are allowed.");
    }
}
