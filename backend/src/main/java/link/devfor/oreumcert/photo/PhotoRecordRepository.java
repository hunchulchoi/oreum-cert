package link.devfor.oreumcert.photo;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoRecordRepository extends JpaRepository<PhotoRecord, UUID> {}
