package com.fongmi.android.tv.bean;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.db.dao.KeepDao;
import com.fongmi.android.tv.impl.Diffable;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.SiteNameStore;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Entity
public class Keep implements Diffable<Keep> {

    @NonNull
    @PrimaryKey
    @SerializedName("key")
    private String key;
    @SerializedName("siteName")
    private String siteName;
    @SerializedName("vodName")
    private String vodName;
    @SerializedName("vodPic")
    private String vodPic;
    @SerializedName("createTime")
    private long createTime;
    @SerializedName("type")
    private int type;
    @SerializedName("cid")
    private int cid;

    // Only the most recent playable episode is retained independently of History.
    @SerializedName("episodeRemarks")
    @ColumnInfo(defaultValue = "")
    private String episodeRemarks;
    @SerializedName("episodeUrl")
    @ColumnInfo(defaultValue = "")
    private String episodeUrl;
    @SerializedName("episodeNumber")
    @ColumnInfo(defaultValue = "0")
    private int episodeNumber;
    @SerializedName("position")
    @ColumnInfo(defaultValue = "0")
    private long position;
    @SerializedName("duration")
    @ColumnInfo(defaultValue = "0")
    private long duration;
    @SerializedName("vodFlag")
    @ColumnInfo(defaultValue = "")
    private String vodFlag;
    @SerializedName("mediaType")
    @ColumnInfo(defaultValue = "")
    private String mediaType;
    @SerializedName("tmdbId")
    @ColumnInfo(defaultValue = "0")
    private int tmdbId;
    @SerializedName("tmdbSeasonNumber")
    @ColumnInfo(defaultValue = "0")
    private int tmdbSeasonNumber;
    @SerializedName("tmdbEpisodeNumber")
    @ColumnInfo(defaultValue = "0")
    private int tmdbEpisodeNumber;
    @SerializedName("progressTime")
    @ColumnInfo(defaultValue = "0")
    private long progressTime;

    public static List<Keep> arrayFrom(String str) {
        Type listType = TypeToken.getParameterized(List.class, Keep.class).getType();
        List<Keep> items = App.gson().fromJson(str, listType);
        return items == null ? Collections.emptyList() : items;
    }

    public static Keep find(String key) {
        return find(VodConfig.getCid(), key);
    }

    public static Keep find(int cid, String key) {
        Keep keep = AppDatabase.get().getKeepDao().find(cid, key);
        if (keep != null || key == null) return keep;
        String alias = alternateKey(cid, key);
        return key.equals(alias) ? null : AppDatabase.get().getKeepDao().find(cid, alias);
    }

    // Only site@@@vod and site@@@vod@@@<this cid> are interchangeable.
    public static String alternateKey(int cid, String key) {
        String[] parts = key.split(AppDatabase.SYMBOL, -1);
        if (parts.length < 2 || parts[0].isEmpty() || parts[1].isEmpty()) return key;
        if (parts.length == 2) return key + AppDatabase.SYMBOL + cid;
        if (parts.length == 3 && parts[2].equals(Integer.toString(cid))) return parts[0] + AppDatabase.SYMBOL + parts[1];
        return key;
    }

    public static boolean exist(String key) {
        return AppDatabase.get().getKeepDao().find(key) != null;
    }

    /** Called inside the accepted history write. UPDATE only: never recreate a removed favorite. */
    public static void mirrorProgress(History history) {
        if (history == null || history.getKey() == null || Setting.isIncognito()) return;
        int cid = history.getCid();
        String key = history.getKey();
        KeepDao dao = AppDatabase.get().getKeepDao();
        for (Keep keep : dao.findAliases(cid, key, alternateKey(cid, key))) {
            if (keep.applyProgress(history)) dao.update(keep);
        }
    }

    /** Reconstruct a playback candidate without inserting History or publishing a history event. */
    static History resumeProgress(int cid, String key, List<Flag> flags, TmdbItem item, int expectedSeason) {
        KeepDao dao = AppDatabase.get().getKeepDao();
        for (Keep keep : dao.findAliases(cid, key, alternateKey(cid, key))) {
            if (!keep.hasProgress()) continue;
            if (item != null && item.getTmdbId() > 0 && keep.tmdbId > 0 && item.getTmdbId() != keep.tmdbId) continue;
            if (item != null && !keep.getMediaType().isEmpty() && !TextUtils.isEmpty(item.getMediaType())
                    && !keep.getMediaType().equalsIgnoreCase(item.getMediaType())) continue;
            History history = new History().cid(cid);
            history.setKey(key);
            history.setVodName(keep.getVodName());
            history.setVodPic(keep.getVodPic());
            history.setVodFlag(keep.getVodFlag());
            history.setVodRemarks(keep.getEpisodeRemarks().isEmpty() && keep.episodeNumber > 0
                    ? Integer.toString(keep.episodeNumber) : keep.getEpisodeRemarks());
            history.setEpisodeUrl(keep.getEpisodeUrl());
            history.setPosition(keep.position);
            history.setDuration(keep.duration);
            history.setMediaType(keep.getMediaType());
            history.setTmdbId(keep.tmdbId);
            history.setTmdbEpisodeNumber(keep.tmdbEpisodeNumber);
            history.setTmdbSeasonNumber(keep.tmdbSeasonNumber);
            history.setCreateTime(keep.progressTime);
            if (History.isSeasonEligible(history, key, expectedSeason)) {
                return History.findPlaybackCandidate(key, Collections.singletonList(history), flags, expectedSeason);
            }
        }
        return null;
    }

    public static void deleteAll() {
        AppDatabase.get().getKeepDao().delete();
    }

    public static void delete(int cid) {
        AppDatabase.get().getKeepDao().delete(cid);
    }

    public static void delete(String key) {
        AppDatabase.get().getKeepDao().delete(key);
    }

    public static List<Keep> getVod() {
        return AppDatabase.get().getKeepDao().getVod();
    }

    /** Present old WebHome and player aliases as one card without changing the sync payload. */
    public static List<Keep> getVodForDisplay() {
        Map<String, Keep> cards = new LinkedHashMap<>();
        for (Keep item : getVod()) {
            String alias = alternateKey(item.cid, item.key);
            String id = item.cid + AppDatabase.SYMBOL + (alias.length() > item.key.length() ? alias : item.key);
            Keep shown = cards.get(id);
            if (shown == null || item.progressTime > shown.progressTime) cards.put(id, item);
        }
        return new ArrayList<>(cards.values());
    }

    public static List<Keep> getLive() {
        return AppDatabase.get().getKeepDao().getLive();
    }

    public static void sync(List<Config> configs, List<Keep> targets) {
        targets.forEach(target -> configs.stream()
                .filter(config -> target.getCid() == config.getId()).findFirst()
                .ifPresent(config -> target.save(Config.find(config).getId())));
    }

    @NonNull
    public String getKey() {
        return key;
    }

    public void setKey(@NonNull String key) {
        this.key = key;
    }

    public String getSiteName() {
        if (getType() != 0 || !getKey().contains(AppDatabase.SYMBOL)) return siteName;
        return SiteNameStore.getDisplayName(getCid(), getSiteKey(), siteName);
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public String getVodName() {
        return vodName;
    }

    public void setVodName(String vodName) {
        this.vodName = vodName;
    }

    public String getVodPic() {
        return vodPic;
    }

    public void setVodPic(String vodPic) {
        this.vodPic = vodPic;
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public int getCid() {
        return cid;
    }

    public void setCid(int cid) {
        this.cid = cid;
    }

    public String getEpisodeRemarks() {
        return episodeRemarks == null ? "" : episodeRemarks;
    }

    public void setEpisodeRemarks(String episodeRemarks) {
        this.episodeRemarks = episodeRemarks;
    }

    public String getEpisodeUrl() {
        return episodeUrl == null ? "" : episodeUrl;
    }

    public void setEpisodeUrl(String episodeUrl) {
        this.episodeUrl = episodeUrl;
    }

    public int getEpisodeNumber() {
        return episodeNumber;
    }

    public void setEpisodeNumber(int episodeNumber) {
        this.episodeNumber = episodeNumber;
    }

    public long getPosition() {
        return position;
    }

    public void setPosition(long position) {
        this.position = position;
    }

    public long getDuration() {
        return duration;
    }

    public void setDuration(long duration) {
        this.duration = duration;
    }

    public String getVodFlag() {
        return vodFlag == null ? "" : vodFlag;
    }

    public void setVodFlag(String vodFlag) {
        this.vodFlag = vodFlag;
    }

    public String getMediaType() {
        return mediaType == null ? "" : mediaType;
    }

    public void setMediaType(String mediaType) {
        this.mediaType = mediaType;
    }

    public int getTmdbId() {
        return tmdbId;
    }

    public void setTmdbId(int tmdbId) {
        this.tmdbId = tmdbId;
    }

    public int getTmdbSeasonNumber() {
        return tmdbSeasonNumber;
    }

    public void setTmdbSeasonNumber(int tmdbSeasonNumber) {
        this.tmdbSeasonNumber = tmdbSeasonNumber;
    }

    public int getTmdbEpisodeNumber() {
        return tmdbEpisodeNumber;
    }

    public void setTmdbEpisodeNumber(int tmdbEpisodeNumber) {
        this.tmdbEpisodeNumber = tmdbEpisodeNumber;
    }

    public long getProgressTime() {
        return progressTime;
    }

    public void setProgressTime(long progressTime) {
        this.progressTime = progressTime;
    }

    /** 是否已有可展示/续播的进度。 */
    public boolean hasProgress() {
        return episodeNumber > 0 || position > 0 || !getEpisodeRemarks().isEmpty() || !getEpisodeUrl().isEmpty();
    }

    private boolean applyProgress(History history) {
        if (history == null || history.getCreateTime() < progressTime) return false;
        String remarks = history.getVodRemarks() == null ? "" : history.getVodRemarks();
        String url = history.getEpisodeUrl() == null ? "" : history.getEpisodeUrl();
        String flag = history.getVodFlag() == null ? "" : history.getVodFlag();
        String mediaType = history.getMediaType() == null ? "" : history.getMediaType();
        int number = history.getTmdbEpisodeNumber() > 0 ? history.getTmdbEpisodeNumber() : Math.max(0, Util.getEpisodeNumber(remarks));
        long pos = Math.max(0, history.getPosition());
        long dur = Math.max(0, history.getDuration());
        if (pos == 0) {
            if (history.getCreateTime() <= 0 || (number == 0 && remarks.isEmpty() && url.isEmpty())) return false;
            boolean seasonChanged = tmdbSeasonNumber != history.getTmdbSeasonNumber()
                    && tmdbEpisodeNumber > 0 && history.getTmdbEpisodeNumber() > 0;
            boolean sameEpisode = number > 0 && episodeNumber > 0 ? number == episodeNumber
                    : !url.isEmpty() && url.equals(getEpisodeUrl()) || !remarks.isEmpty() && remarks.equals(getEpisodeRemarks());
            if (position > 0 && !seasonChanged && sameEpisode) return false;
        }
        boolean changed = !remarks.equals(getEpisodeRemarks()) || !url.equals(getEpisodeUrl())
                || number != episodeNumber || pos != position || dur != duration
                || !flag.equals(getVodFlag()) || !mediaType.equals(getMediaType())
                || history.getTmdbId() != tmdbId || history.getTmdbSeasonNumber() != tmdbSeasonNumber
                || history.getTmdbEpisodeNumber() != tmdbEpisodeNumber;
        if (!changed) return false;
        setEpisodeRemarks(remarks);
        setEpisodeUrl(url);
        setEpisodeNumber(number);
        setPosition(pos);
        setDuration(dur);
        setVodFlag(flag);
        setMediaType(mediaType);
        setTmdbId(history.getTmdbId());
        setTmdbSeasonNumber(history.getTmdbSeasonNumber());
        setTmdbEpisodeNumber(history.getTmdbEpisodeNumber());
        setProgressTime(history.getCreateTime());
        return true;
    }

    /** 收藏条目展示用的集数文案，例如「第03集」；无进度时返回空串。 */
    public String getProgressLabel() {
        if (episodeNumber > 0) return ResUtil.getString(R.string.keep_episode_number, episodeNumber);
        String remarks = getEpisodeRemarks();
        if (remarks.isEmpty() || remarks.equals(getVodName())) return "";
        return remarks;
    }

    public String getSiteKey() {
        return getKey().split(AppDatabase.SYMBOL)[0];
    }

    public String getVodId() {
        return getKey().split(AppDatabase.SYMBOL)[1];
    }

    public void save(int cid) {
        setCid(cid);
        save();
    }

    /** Seed once when the user favorites a title after watching it. */
    public void saveWithProgress(@Nullable History current) {
        AppDatabase.get().runInTransaction(() -> {
            if (type == 0 && !Setting.isIncognito()) {
                String alias = alternateKey(cid, key);
                History saved = History.find(cid, key);
                History other = key.equals(alias) ? null : History.find(cid, alias);
                if (other != null && (saved == null || other.getCreateTime() > saved.getCreateTime())) saved = other;
                applyProgress(saved);
                if (current != null && current.getCid() == cid && (key.equals(current.getKey()) || alias.equals(current.getKey()))) {
                    applyProgress(current);
                }
            }
            save();
        });
    }

    public void save() {
        KeepDao dao = AppDatabase.get().getKeepDao();
        if (type != 0) {
            dao.insertOrUpdate(this);
            return;
        }
        AppDatabase.get().runInTransaction(() -> {
            Keep existing = dao.find(cid, key);
            if (existing != null && existing.hasProgress() && existing.progressTime >= progressTime) {
                // Metadata refreshes can race a background history write. Keep the latest snapshot.
                existing.setSiteName(siteName);
                existing.setVodName(vodName);
                existing.setVodPic(vodPic);
                existing.setCreateTime(createTime);
                dao.update(existing);
            } else {
                dao.insertOrUpdate(this);
            }
        });
    }

    public Keep delete() {
        deleteFavorite();
        String alias = alternateKey(cid, key);
        if (!alias.equals(key)) {
            Keep other = AppDatabase.get().getKeepDao().find(cid, alias);
            if (other != null) other.deleteFavorite();
        }
        return this;
    }

    private void deleteFavorite() {
        if (!com.fongmi.android.tv.webdav.WebDavPcFavoriteRemovals.deleteIfEligible(this)) deleteForRekey();
    }

    public void deleteForRekey() {
        AppDatabase.get().getKeepDao().delete(getCid(), getKey());
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Keep it)) return false;
        return Objects.equals(getKey(), it.getKey());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getKey());
    }

    @Override
    public boolean isSameItem(Keep other) {
        return equals(other);
    }

    @Override
    public boolean isSameContent(Keep other) {
        return Objects.equals(getVodName(), other.getVodName()) && Objects.equals(getVodPic(), other.getVodPic())
                && createTime == other.createTime && progressTime == other.progressTime
                && getEpisodeRemarks().equals(other.getEpisodeRemarks()) && getEpisodeUrl().equals(other.getEpisodeUrl())
                && episodeNumber == other.episodeNumber && position == other.position && duration == other.duration
                && getVodFlag().equals(other.getVodFlag()) && getMediaType().equals(other.getMediaType())
                && tmdbId == other.tmdbId && tmdbSeasonNumber == other.tmdbSeasonNumber
                && tmdbEpisodeNumber == other.tmdbEpisodeNumber;
    }
}
