package com.educore.lms.material;

import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface MaterialService {

    List<MaterialResponse> list(Long moduleId, String currentUserEmail);

    MaterialResponse get(Long materialId, String currentUserEmail);

    MaterialResponse upload(
            Long moduleId,
            MultipartFile file,
            String title,
            String description,
            String externalUrl,
            String currentUserEmail
    );

    MaterialDownload download(Long materialId, String currentUserEmail);

    void delete(Long materialId, String currentUserEmail);
}
