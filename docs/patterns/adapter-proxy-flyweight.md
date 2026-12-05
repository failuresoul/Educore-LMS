# Structural Design Patterns in EduCore LMS

This document explains the three structural Gang of Four patterns implemented in EduCore LMS: **Adapter**, **Proxy**, and **Flyweight**.

---

## 1. Adapter Pattern (`com.educore.lms.storage`)

### Problem
Materials and assignment submissions need to store, load, and delete files without coupling business services to a specific storage backend. Local disk storage uses `java.nio.file.Files`, while cloud storage uses the Cloudinary Java SDK (`Cloudinary.uploader()`), which have completely incompatible APIs.

### Class Diagram
```mermaid
classDiagram
    class MaterialAndSubmissionServices {
        <<client>>
    }
    class StorageService {
        <<interface>>
        +store(file: MultipartFile, folder: String) StoredFile
        +load(storageKey: String) Resource
        +delete(storageKey: String) void
        +publicUrl(storageKey: String) String
    }
    class LocalFileStorageAdapter {
        -rootLocation: Path
        +store(file, folder) StoredFile
        +load(storageKey) Resource
        +delete(storageKey) void
        +publicUrl(storageKey) String
    }
    class CloudinaryStorageAdapter {
        -cloudinary: Cloudinary
        +store(file, folder) StoredFile
        +load(storageKey) Resource
        +delete(storageKey) void
        +publicUrl(storageKey) String
    }
    class FilesAPI {
        <<adaptee: java.nio.file.Files>>
    }
    class CloudinarySDK {
        <<adaptee: com.cloudinary.Cloudinary>>
    }
    class StorageConfig {
        +localStorageService() StorageService
        +cloudinaryStorageService() StorageService
    }

    MaterialAndSubmissionServices --> StorageService
    StorageService <|.. LocalFileStorageAdapter
    StorageService <|.. CloudinaryStorageAdapter
    LocalFileStorageAdapter --> FilesAPI : adapts
    CloudinaryStorageAdapter --> CloudinarySDK : adapts
    StorageConfig ..> LocalFileStorageAdapter : "@ConditionalOnProperty(local)"
    StorageConfig ..> CloudinaryStorageAdapter : "@ConditionalOnProperty(cloudinary)"
```

### Participants Mapped to EduCore Classes
| GoF Participant | EduCore Class | Role |
|---|---|---|
| **Target** | `com.educore.lms.storage.StorageService` | Common interface (`store`, `load`, `delete`, `publicUrl`) used by all feature services. |
| **Adapter** | `LocalFileStorageAdapter`, `CloudinaryStorageAdapter` | Convert incompatible storage APIs into `StorageService` and return `StoredFile`. |
| **Adaptee** | `java.nio.file.Files` / `com.cloudinary.Cloudinary` | Underlying local filesystem API and Cloudinary SDK. |
| **Client** | `RealMaterialService`, `AssignmentService`, `SubmissionService` | Depend only on `StorageService`; `StorageConfig` selects the active adapter via `@ConditionalOnProperty`. |

### 3-Sentence Demo Explanation
> "Our application needs to store course materials and student submissions either on the local filesystem during development or on Cloudinary in production, without any service knowing which provider is active. Using the **Adapter** pattern, `LocalFileStorageAdapter` and `CloudinaryStorageAdapter` both implement our `StorageService` target interface while wrapping `java.nio.file.Files` and the Cloudinary SDK respectively. `StorageConfig` selects the right adapter via `@ConditionalOnProperty(app.storage.type)`, so switching storage backends requires zero changes to business logic."

---

## 2. Proxy Pattern — Protection Proxy (`com.educore.lms.material`)

### Problem
Course materials must be strictly protected: admins have full access, teachers may only manage or read materials for courses they own, and enrolled students may only read or download materials—never upload or delete them. Mixing these authorization and audit-logging checks into `RealMaterialService` would clutter core persistence and storage logic.

### Class Diagram
```mermaid
classDiagram
    class MaterialController {
        <<client>>
        -materialService: MaterialService
    }
    class MaterialService {
        <<interface>>
        +list(moduleId, email) List~MaterialResponse~
        +get(materialId, email) MaterialResponse
        +upload(moduleId, file, title, desc, url, email) MaterialResponse
        +download(materialId, email) MaterialDownload
        +delete(materialId, email) void
    }
    class MaterialAccessProxy {
        <<@Primary>>
        -realMaterialService: RealMaterialService
        -enrollmentService: EnrollmentService
        +list(moduleId, email) List~MaterialResponse~
        +get(materialId, email) MaterialResponse
        +upload(moduleId, file, title, desc, url, email) MaterialResponse
        +download(materialId, email) MaterialDownload
        +delete(materialId, email) void
    }
    class RealMaterialService {
        -materialRepository: MaterialRepository
        -storageService: StorageService
        +list(moduleId, email) List~MaterialResponse~
        +get(materialId, email) MaterialResponse
        +upload(moduleId, file, title, desc, url, email) MaterialResponse
        +download(materialId, email) MaterialDownload
        +delete(materialId, email) void
    }

    MaterialController --> MaterialService
    MaterialService <|.. MaterialAccessProxy
    MaterialService <|.. RealMaterialService
    MaterialAccessProxy --> RealMaterialService : delegates when authorized
```

### Participants Mapped to EduCore Classes
| GoF Participant | EduCore Class | Role |
|---|---|---|
| **Subject** | `com.educore.lms.material.MaterialService` | Common interface for listing, reading, uploading, downloading, and deleting materials. |
| **Proxy** | `com.educore.lms.material.MaterialAccessProxy` (`@Primary`) | Enforces role, course ownership, and `EnrollmentService.isEnrolled(...)` checks, logs downloads, and throws `ForbiddenOperationException` when unauthorized. |
| **RealSubject** | `com.educore.lms.material.RealMaterialService` | Executes the actual database and `StorageService` operations only after the proxy grants access. |
| **Client** | `com.educore.lms.material.MaterialController` | Injects `MaterialService` and transparently receives the `@Primary` proxy bean. |

### 3-Sentence Demo Explanation
> "To enforce fine-grained access control and download auditing on course materials without polluting business logic, we implemented a **Protection Proxy** in `MaterialAccessProxy`. Marked `@Primary` on the `MaterialService` interface, it intercepts every request from `MaterialController` to verify whether the caller is an admin, the owning teacher, or an actively enrolled student before delegating to `RealMaterialService`. If access is denied, it throws `ForbiddenOperationException` immediately so the real service is never invoked, and on allowed downloads it logs who downloaded what and when."

---

## 3. Flyweight Pattern (`com.educore.lms.material`)

### Problem
Thousands of `Material` records share the same static file-type metadata—such as human-readable label (`"PDF Document"`), Bootstrap icon class (`"bi-file-earmark-pdf"`), previewability flag, and category (`"DOCUMENT"`). Duplicating these immutable strings and flags on every material entity or response wastes memory and scatters extension-to-icon mapping logic.

### Class Diagram
```mermaid
classDiagram
    class MaterialMapper {
        <<client>>
        -fileTypeFlyweightFactory: FileTypeFlyweightFactory
        +toResponse(material: Material) MaterialResponse
    }
    class FileTypeFlyweightFactory {
        -cache: ConcurrentMap~String, FileTypeInfo~
        +getFileTypeInfo(extension: String) FileTypeInfo
        +cacheSize() int
    }
    class FileTypeInfo {
        <<flyweight: immutable record>>
        +extension: String
        +label: String
        +bootstrapIconClass: String
        +previewable: boolean
        +category: String
    }
    class MaterialResponse {
        +id: Long
        +title: String
        +sizeBytes: Long
        +url: String
        +fileType: FileTypeInfo
    }

    MaterialMapper --> FileTypeFlyweightFactory : requests shared state
    FileTypeFlyweightFactory o--> FileTypeInfo : caches by extension
    MaterialResponse --> FileTypeInfo : shares intrinsic state
```

### Participants Mapped to EduCore Classes
| GoF Participant | EduCore Class | Role |
|---|---|---|
| **Flyweight** | `com.educore.lms.material.FileTypeInfo` | Immutable `final` record holding intrinsic state (`extension`, `label`, `bootstrapIconClass`, `previewable`, `category`). |
| **FlyweightFactory** | `com.educore.lms.material.FileTypeFlyweightFactory` | Maintains a `ConcurrentHashMap` cache and returns the exact same `FileTypeInfo` instance per normalized extension (with `"unknown"` fallback). |
| **Extrinsic State / Context** | `com.educore.lms.material.MaterialResponse` | Combines per-material extrinsic state (`title`, `sizeBytes`, `url`) with the shared `FileTypeInfo`. |
| **Client** | `com.educore.lms.material.MaterialMapper` | Obtains shared `FileTypeInfo` instances from `FileTypeFlyweightFactory` when mapping `Material` entities. |

### 3-Sentence Demo Explanation
> "Every material response needs UI metadata like its Bootstrap icon class, category, and whether it can be previewed, which is identical for all files of the same extension. Using the **Flyweight** pattern, `FileTypeFlyweightFactory` caches immutable `FileTypeInfo` records in a `ConcurrentHashMap` and returns the exact same shared instance for repeated or case-insensitive extension lookups, falling back to a shared `unknown` instance. `MaterialResponse` then combines each material's unique extrinsic state—title, size, and URL—with that shared `FileTypeInfo` so memory stays bounded even across thousands of materials."

---

## README Design Patterns Table Rows (For Team Lead)

```markdown
| **Adapter** | `StorageService` with `LocalFileStorageAdapter` and `CloudinaryStorageAdapter` | `com.educore.lms.storage` | Decouples file storage from `java.nio.file.Files` and Cloudinary SDK behind one interface (`@ConditionalOnProperty`). |
| **Proxy** | `MaterialAccessProxy` wrapping `RealMaterialService` (`MaterialService`) | `com.educore.lms.material` | Protection proxy enforcing admin/owner-teacher/enrolled-student access rules and auditing every material download. |
| **Flyweight** | `FileTypeFlyweightFactory` & `FileTypeInfo` | `com.educore.lms.material` | Shares immutable file-type intrinsic metadata (icon, category, previewable) across all materials via a `ConcurrentHashMap` cache. |
```
