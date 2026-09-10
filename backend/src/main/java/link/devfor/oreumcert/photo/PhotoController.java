package link.devfor.oreumcert.photo;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/verifications/{verificationId}/photos")
public class PhotoController {
    private final PhotoUploadService uploads;
    public PhotoController(PhotoUploadService uploads) { this.uploads = uploads; }

    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse upload(@RequestHeader(value = "X-Demo-User", defaultValue = "starter") String userRef,
                                 @PathVariable UUID verificationId, @RequestPart List<MultipartFile> files,
                                 @RequestParam int coverIndex) throws IOException {
        var batch = new java.util.ArrayList<PhotoUploadService.Upload>();
        for (int index = 0; index < files.size(); index++) {
            var file = files.get(index);
            String key = PrivatePhotoObjectKey.create(userRef, verificationId, index + 1, file.getOriginalFilename());
            long pixels;
            try (var dimensions = file.getInputStream()) { pixels = ImageDimensions.pixels(dimensions); }
            batch.add(new PhotoUploadService.Upload(key, file.getContentType(), file.getSize(), pixels, file.getInputStream()));
        }
        uploads.uploadBatch(userRef, verificationId, batch, coverIndex, Instant.now());
        return new UploadResponse(files.size());
    }
    public record UploadResponse(int uploadedCount) {}
}
