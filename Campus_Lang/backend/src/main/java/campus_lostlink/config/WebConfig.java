package campus_lostlink.config;

import campus_lostlink.service.PhotoStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Web MVC configuration for serving uploaded images and allowing cross-origin
 * requests from local development servers (such as VS Code Live Server).
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path primaryDir = PhotoStorageService.resolveUploadDirectory(uploadDir);
        Path rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path backendDir = Paths.get("backend", uploadDir).toAbsolutePath().normalize();

        String primaryUri = ensureTrailingSlash(primaryDir.toUri().toString());
        String rootUri = ensureTrailingSlash(rootDir.toUri().toString());
        String backendUri = ensureTrailingSlash(backendDir.toUri().toString());

        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(primaryUri, rootUri, backendUri);
    }

    private String ensureTrailingSlash(String uri) {
        return uri.endsWith("/") ? uri : uri + "/";
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*");

        registry.addMapping("/uploads/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "HEAD", "OPTIONS")
                .allowedHeaders("*");
    }
}
