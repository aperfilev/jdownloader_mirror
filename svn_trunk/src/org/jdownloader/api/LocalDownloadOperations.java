package org.jdownloader.api;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jd.controlling.downloadcontroller.DownloadController;
import jd.controlling.downloadcontroller.DownloadWatchDog;
import jd.plugins.DownloadLink;
import jd.plugins.FilePackage;
import jd.plugins.download.DownloadLinkDownloadable;
import jd.plugins.download.HashInfo;
import jd.plugins.download.HashResult;

import org.appwork.utils.logging2.LogInterface;
import org.jdownloader.logging.LogController;
import org.jdownloader.plugins.FinalLinkState;

public class LocalDownloadOperations {
    public List<Map<String, Object>> list(String search, int offset, int limit) {
        final List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        final String needle = search == null ? "" : search.toLowerCase(Locale.ENGLISH);
        int matches = 0;
        for (final FilePackage pkg : DownloadController.getInstance().getPackagesCopy()) {
            final boolean lock = pkg.getModifyLock().readLock();
            try {
                for (final DownloadLink link : pkg.getChildren()) {
                    final String name = link.getView().getDisplayName();
                    final String host = link.getHost();
                    final String url = link.getPluginPatternMatcher();
                    if (!contains(name, needle) && !contains(host, needle) && !contains(url, needle) && !contains(pkg.getName(), needle)) {
                        continue;
                    }
                    if (matches++ < offset) {
                        continue;
                    }
                    final Map<String, Object> item = new LinkedHashMap<String, Object>();
                    item.put("id", Long.toString(link.getUniqueID().getID()));
                    item.put("packageId", Long.toString(pkg.getUniqueID().getID()));
                    item.put("name", name);
                    item.put("packageName", pkg.getName());
                    item.put("host", host);
                    item.put("url", url);
                    item.put("downloadFolder", link.getDownloadDirectory());
                    item.put("bytesLoaded", link.getView().getBytesLoaded());
                    item.put("bytesTotal", link.getView().getBytesTotal());
                    item.put("enabled", link.isEnabled());
                    item.put("running", link.getDownloadLinkController() != null);
                    final FinalLinkState state = link.getFinalLinkState();
                    item.put("finished", FinalLinkState.CheckFinished(state));
                    item.put("state", state == null ? null : state.name());
                    final long job = link.getJobID();
                    item.put("jobId", job < 0 ? null : Long.toString(job));
                    result.add(item);
                    if (result.size() == limit) {
                        return result;
                    }
                }
            } finally {
                pkg.getModifyLock().readUnlock(lock);
            }
        }
        return result;
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ENGLISH).contains(needle);
    }

    public boolean remove(long id) {
        final DownloadLink link = DownloadController.getInstance().getLinkByID(id);
        if (link == null) {
            return false;
        }
        DownloadController.getInstance().removeChildren(Collections.singletonList(link));
        return true;
    }

    public String retry(long id) {
        final DownloadLink link = DownloadController.getInstance().getLinkByID(id);
        if (link == null) {
            return "not_found";
        }
        if (!link.isEnabled() || FinalLinkState.CheckFinished(link.getFinalLinkState())) {
            return "conflict";
        }
        final DownloadWatchDog watchdog = DownloadWatchDog.getInstance();
        watchdog.resume(Collections.singletonList(link));
        watchdog.startDownloads();
        return "accepted";
    }

    public Map<String, Object> verify(long id) {
        final Map<String, Object> result = new LinkedHashMap<String, Object>();
        final DownloadLink link = DownloadController.getInstance().getLinkByID(id);
        if (link == null) {
            result.put("status", "not_found");
            return result;
        }
        if (link.getDownloadLinkController() != null || !FinalLinkState.CheckFinished(link.getFinalLinkState())) {
            result.put("status", "conflict");
            return result;
        }
        final DownloadLinkDownloadable downloadable = new DownloadLinkDownloadable(link) {
            @Override
            public LogInterface getLogger() {
                return LogController.CL();
            }
        };
        final HashInfo hash = downloadable.getHashInfo();
        if (hash == null || hash.isNone()) {
            result.put("status", "no_checksum");
            return result;
        }
        final File file = new File(downloadable.getFileOutput());
        if (!file.isFile()) {
            result.put("status", "file_missing");
            return result;
        }
        final long size = file.length();
        final long modified = file.lastModified();
        final HashResult checked = downloadable.getHashResult(hash, file);
        if (checked == null || checked.getFileHash() == null) {
            result.put("status", "error");
        } else if (link.getDownloadLinkController() != null || !FinalLinkState.CheckFinished(link.getFinalLinkState()) || !file.isFile() || size != file.length() || modified != file.lastModified()) {
            result.put("status", "changed");
        } else {
            result.put("status", checked.match() ? "match" : "mismatch");
            result.put("algorithm", hash.getType().name());
            result.put("expected", hash.getHash());
            result.put("actual", checked.getFileHash());
        }
        return result;
    }
}
