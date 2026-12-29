package com.fongmi.android.tv.bean;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.impl.Diffable;
import com.fongmi.android.tv.setting.SiteNameStore;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;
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
        return AppDatabase.get().getKeepDao().find(cid, key);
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

    public void save() {
        AppDatabase.get().getKeepDao().insertOrUpdate(this);
    }

    public Keep delete() {
        if (!com.fongmi.android.tv.webdav.WebDavPcFavoriteRemovals.deleteIfEligible(this)) deleteForRekey();
        return this;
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
        return getVodName().equals(other.getVodName()) && getVodPic().equals(other.getVodPic()) && getCreateTime() == other.getCreateTime();
    }
}
