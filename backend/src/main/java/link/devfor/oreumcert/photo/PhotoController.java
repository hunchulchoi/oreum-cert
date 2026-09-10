package link.devfor.oreumcert.photo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.verification.VerificationUploadAuthorization;
import link.devfor.oreumcert.verification.VerificationWorkflowService;
import link.devfor.oreumcert.verification.VerificationStatus;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.auth.CurrentActorArgument;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
    private final PhotoAccessService access;
    private final VerificationUploadAuthorization authorization;
    private final VerificationWorkflowService workflow;
    public PhotoController(PhotoUploadService uploads, PhotoAccessService access, VerificationUploadAuthorization authorization,
                           VerificationWorkflowService workflow) {
        this.uploads = uploads;
        this.access = access;
        this.authorization = authorization;
        this.workflow = workflow;
    }

    @GetMapping("/{photoId}/access-link")
    public AccessLinkResponse accessLink(@CurrentActorArgument CurrentActor actor,
                                         @PathVariable UUID verificationId, @PathVariable UUID photoId) {
        return new AccessLinkResponse(access.link(photoId, verificationId, actor.userRef(), actor.isAdmin()));
    }

    @GetMapping("/{photoId}/thumbnail-access-link")
    public AccessLinkResponse thumbnailAccessLink(@CurrentActorArgument CurrentActor actor,
                                                  @PathVariable UUID verificationId, @PathVariable UUID photoId) {
        return new AccessLinkResponse(access.thumbnailLink(photoId, verificationId, actor.userRef(), actor.isAdmin()));
    }

    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse upload(@CurrentActorArgument CurrentActor actor,
                                 @PathVariable UUID verificationId, @RequestPart List<MultipartFile> files,
                                 @RequestParam int coverIndex) throws IOException {
        authorization.requireOwnerCanUpload(actor.userRef(), verificationId);
        var batch = new java.util.ArrayList<PhotoUploadService.Upload>();
        var policy = new PhotoUploadPolicy();
        var sanitizer = new ImageSanitizer();
        var contentTypes = new ImageContentTypeDetector();
        for (int index = 0; index < files.size(); index++) {
            var file = files.get(index);
            byte[] original = file.getBytes();
            contentTypes.requireMatches(file.getContentType(), new ByteArrayInputStream(original));
            String contentHash = PhotoContentHash.sha256(original);
            long pixels;
            try (var dimensions = new ByteArrayInputStream(original)) { pixels = ImageDimensions.pixels(dimensions); }
            var violations = policy.validate(files.size(), 1, file.getContentType(), file.getSize(), pixels);
            if (!violations.isEmpty()) throw new IllegalArgumentException(String.join(" ", violations));
            var sanitized = sanitizer.sanitize(new ByteArrayInputStream(original), file.getContentType());
            String key = PrivatePhotoObjectKey.create(actor.userRef(), verificationId, index + 1,
                    "upload." + ImageSanitizer.extensionFor(sanitized.contentType()));
            byte[] thumbnail = new ImageThumbnail().create(new ByteArrayInputStream(sanitized.bytes()));
            batch.add(new PhotoUploadService.Upload(key, sanitized.contentType(), sanitized.bytes().length, pixels,
                    new ByteArrayInputStream(sanitized.bytes()),
                    new PhotoUploadService.Thumbnail(ThumbnailObjectKey.fromPhotoObjectKey(key), thumbnail), contentHash));
        }
        int existingBatchCount = uploads.existingBatchCountIfEquivalent(verificationId,
                batch.stream().map(PhotoUploadService.Upload::contentHash).toList());
        if (existingBatchCount > 0) return new UploadResponse(existingBatchCount);
        uploads.uploadBatch(actor.userRef(), verificationId, batch, coverIndex, Instant.now());
        workflow.transition(verificationId, VerificationStatus.PROCESSING, actor.userRef(), null, Instant.now());
        workflow.transition(verificationId, VerificationStatus.REVIEW_PENDING, actor.userRef(), null, Instant.now());
        return new UploadResponse(files.size());
    }
    public record UploadResponse(int uploadedCount) {}
    public record AccessLinkResponse(String url) {}
}
