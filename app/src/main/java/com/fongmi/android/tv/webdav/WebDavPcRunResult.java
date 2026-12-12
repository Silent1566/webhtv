package com.fongmi.android.tv.webdav;

public final class WebDavPcRunResult {
    public final boolean success;
    public final int uploaded, downloaded, deleted, skipped, conflicts;
    public final String diagnostic;

    private WebDavPcRunResult(boolean success, int uploaded, int downloaded, int deleted, int skipped, int conflicts,
                              String diagnostic) {
        this.success = success;
        this.uploaded = uploaded;
        this.downloaded = downloaded;
        this.deleted = deleted;
        this.skipped = skipped;
        this.conflicts = conflicts;
        this.diagnostic = diagnostic;
    }

    static WebDavPcRunResult failed(String safeCode) { return failed(safeCode, 0); }

    static WebDavPcRunResult failed(String safeCode, int conflicts) {
        String diagnostic = safeCode == null ? "pc_error" : switch (safeCode) {
            case "pc_busy", "pc_cancelled", "pc_conflict", "pc_disabled", "pc_encrypted", "pc_etag", "pc_format",
                    "pc_journal", "pc_local", "pc_privacy", "pc_read", "pc_settings", "pc_unavailable", "pc_verify", "pc_write" -> safeCode;
            default -> "pc_error";
        };
        return new WebDavPcRunResult(false, 0, 0, 0, 0, conflicts, diagnostic);
    }

    static WebDavPcRunResult complete(int uploaded, int downloaded, int deleted, int skipped, int conflicts) {
        return new WebDavPcRunResult(true, uploaded, downloaded, deleted, skipped, conflicts, "");
    }
}
