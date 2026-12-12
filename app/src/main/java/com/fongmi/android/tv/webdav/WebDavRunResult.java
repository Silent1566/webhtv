package com.fongmi.android.tv.webdav;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class WebDavRunResult {
    public final boolean success, countsConfirmed, transferCountsConfirmed, androidSyncRan;
    public final int uploaded, downloaded, deleted, uploadedFiles, downloadedFiles;
    public final List<WebDavConflict> conflicts;
    public final List<String> warnings;
    public final String message;
    public final WebDavDiagnostic diagnostic;
    public final WebDavPcRunResult pc;

    public WebDavRunResult(boolean success, int uploaded, int downloaded, int deleted, List<WebDavConflict> conflicts,
                           List<String> warnings, String message) {
        this(success, uploaded, downloaded, deleted, conflicts, warnings, message, true, null, 0, 0, false, true, null);
    }

    private WebDavRunResult(boolean success, int uploaded, int downloaded, int deleted, List<WebDavConflict> conflicts,
                            List<String> warnings, String message, boolean countsConfirmed, WebDavDiagnostic diagnostic,
                            int uploadedFiles, int downloadedFiles, boolean transferCountsConfirmed, boolean androidSyncRan,
                            WebDavPcRunResult pc) {
        this.success = success;
        this.uploaded = uploaded;
        this.downloaded = downloaded;
        this.deleted = deleted;
        this.conflicts = Collections.unmodifiableList(new ArrayList<>(conflicts));
        this.warnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        this.message = message;
        this.countsConfirmed = countsConfirmed;
        this.diagnostic = diagnostic;
        this.uploadedFiles = uploadedFiles;
        this.downloadedFiles = downloadedFiles;
        this.transferCountsConfirmed = transferCountsConfirmed;
        this.androidSyncRan = androidSyncRan;
        this.pc = pc;
    }

    WebDavRunResult withTransfers(int uploadedFiles, int downloadedFiles) {
        return new WebDavRunResult(success, uploaded, downloaded, deleted, conflicts, warnings, message,
                countsConfirmed, diagnostic, uploadedFiles, downloadedFiles, true, androidSyncRan, pc);
    }

    WebDavRunResult withPc(WebDavPcRunResult result) {
        return new WebDavRunResult(androidSyncRan ? success : result.success, uploaded, downloaded, deleted,
                conflicts, warnings, message, countsConfirmed, diagnostic, uploadedFiles, downloadedFiles,
                transferCountsConfirmed, androidSyncRan, result);
    }

    static WebDavRunResult androidNotSelected() {
        return new WebDavRunResult(false, 0, 0, 0, Collections.emptyList(), Collections.emptyList(), "",
                false, null, 0, 0, false, false, null);
    }

    public static WebDavRunResult failed(String message, WebDavDiagnostic diagnostic) {
        return new WebDavRunResult(false, 0, 0, 0, Collections.emptyList(), Collections.emptyList(), message,
                false, diagnostic, 0, 0, false, true, null);
    }
}
