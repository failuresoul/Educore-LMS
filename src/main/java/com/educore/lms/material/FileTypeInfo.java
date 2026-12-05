package com.educore.lms.material;

/**
 * Design Pattern: Flyweight - immutable intrinsic state describing a material's file type.
 */
public record FileTypeInfo(
        String extension,
        String label,
        String bootstrapIconClass,
        boolean previewable,
        String category
) {
}
