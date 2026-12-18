package com.clubee.server.modules.file.repository;

import com.clubee.server.modules.file.entity.StoredFile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface StoredFileRepository extends Repository<StoredFile, UUID> {

	StoredFile save(StoredFile file);

	Optional<StoredFile> findById(UUID id);

}
