package link.devfor.oreumcert.photo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PhotoUploadServiceTest {
    @Test
    void persistsMetadataAfterPrivateObjectIsStored() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        service.record("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 5, Instant.EPOCH);
        verify(records).save(any(PhotoRecord.class));
    }
}
