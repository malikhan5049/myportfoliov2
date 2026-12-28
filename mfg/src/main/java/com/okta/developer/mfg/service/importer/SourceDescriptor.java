package com.okta.developer.mfg.service.importer;

import java.net.URI;
import java.util.Locale;

/**
 * Identity and attribution of an offer source. The {@code sourceId} is the stable uppercase key an offer is scoped
 * to: it forms the {@code (source_id, offer_key)} identity, duplicate check and withdrawal scope, and is stored on
 * {@code offer.source_id} and {@code import_run.source_name}. Display metadata and priority are copied onto every
 * offer the adapter imports; the default priority 100 matches the seed/CSV rank.
 */
public record SourceDescriptor(String sourceId, String displayName, String license, URI attributionUrl, int priority) {
    public SourceDescriptor {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank");
        }
        sourceId = sourceId.trim().toUpperCase(Locale.ROOT);
        displayName = displayName == null || displayName.isBlank() ? sourceId : displayName.trim();
        license = license == null || license.isBlank() ? null : license.trim();
    }

    public static SourceDescriptor seed() {
        return new SourceDescriptor("SEED", "MFG Seed", null, null, 100);
    }

    public static SourceDescriptor fileDropCsv() {
        return new SourceDescriptor("FILE_DROP_CSV", "File-drop CSV", null, null, 100);
    }

    public static SourceDescriptor adminUpload() {
        return new SourceDescriptor("ADMIN_UPLOAD", "Admin upload", null, null, 100);
    }

    /** The descriptor an adapter that does not declare its own identity reports. */
    public static SourceDescriptor legacySource() {
        return new SourceDescriptor("LEGACY_SOURCE", "Legacy source", null, null, 100);
    }

    /**
     * Descriptor for a CSV adapter configured with a source id: the well-known CSV ids carry a readable display
     * name, any other id uses itself as its display name. The descriptor normalizes the id to uppercase.
     */
    public static SourceDescriptor forCsv(String sourceId) {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank");
        }
        String normalized = sourceId.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "SEED" -> seed();
            case "FILE_DROP_CSV" -> fileDropCsv();
            case "ADMIN_UPLOAD" -> adminUpload();
            default -> new SourceDescriptor(normalized, normalized, null, null, 100);
        };
    }
}
