package com.educore.lms.material;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaterialRepository extends JpaRepository<Material, Long> {

    List<Material> findByModuleIdOrderByCreatedAtAsc(Long moduleId);

    List<Material> findByUploadedById(Long uploadedById);
}
