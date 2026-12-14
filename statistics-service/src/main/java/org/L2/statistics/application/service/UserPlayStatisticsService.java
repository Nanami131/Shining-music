package org.L2.statistics.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.L2.common.R;
import org.L2.common.constant.EventType;
import org.L2.common.event.PlaybackEventMessage;
import org.L2.statistics.application.dto.UserPlayCountByDateDTO;
import org.L2.statistics.application.dto.UserTopSongDTO;
import org.L2.statistics.application.enums.PlayStatDimension;
import org.L2.statistics.domain.model.UserDailyPlayCount;
import org.L2.statistics.domain.model.UserSongPlayRecord;
import org.L2.statistics.domain.model.UserTopSong;
import org.L2.statistics.domain.service.UserPlayRecordDomainService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户听歌统计应用服务。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserPlayStatisticsService {

    private static final int DEFAULT_TOP_LIMIT = 10;
    private static final int MAX_TOP_LIMIT = 20;
    public static final int DEFAULT_HISTORY_PAGE_SIZE = 50;
    public static final int MAX_HISTORY_PAGE_SIZE = 200;

    private final UserPlayRecordDomainService userPlayRecordDomainService;

    /**
     * 根据播放事件保存一条听歌记录。
     *
     * @param message 播放事件消息，内部包含用户与歌曲信息
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveFromEvent(PlaybackEventMessage message) {
        if (message == null || message.getUser() == null || message.getPlayback() == null) {
            log.warn("PlaybackEventMessage is incomplete, ignore. message={}", message);
            return;
        }
        Long userId = message.getUser().getUserId();
        Long songId = message.getPlayback().getSongId();
        if (userId == null || songId == null) {
            log.warn("PlaybackEventMessage missing userId or songId, ignore. userId={}, songId={}", userId, songId);
            return;
        }

        String eventName = (message.getEvent() != null) ? message.getEvent().getEventName() : null;

        String playSessionId = message.getPlayback().getPlaySessionId();

        LocalDateTime playedAt = message.getPlayback().getPlayedAt();
        if (playedAt == null && message.getEvent() != null) {
            playedAt = message.getEvent().getOccurredAt();
        }
        if (playedAt == null) {
            playedAt = LocalDateTime.now();
        }

        if (EventType.EVENT_NAME_SONG_PLAY_END.equals(eventName)) {
            Integer effectiveDurationSec = message.getPlayback().getActualListenedTime() != null
                    ? message.getPlayback().getActualListenedTime()
                    : message.getPlayback().getDurationSec();
            if (playSessionId == null || playSessionId.isBlank()) {
                // 没有会话 ID 的历史客户端沿用既有的结束记录匹配方式。
                userPlayRecordDomainService.updatePlayEndRecord(
                        userId, songId, null,
                        effectiveDurationSec,
                        message.getPlayback().getTotalDurationSec(),
                        message.getPlayback().getCompleted(),
                        message.getPlayback().getSource());
            } else {
                UserSongPlayRecord record = new UserSongPlayRecord()
                        .setUserId(userId)
                        .setSongId(songId)
                        .setPlaySessionId(playSessionId)
                        .setPlayedAt(playedAt)
                        .setDurationSec(effectiveDurationSec)
                        .setTotalDuration(message.getPlayback().getTotalDurationSec())
                        .setCompleted(message.getPlayback().getCompleted())
                        .setSource(message.getPlayback().getSource());
                userPlayRecordDomainService.upsertPlayEndRecord(record);
            }
            log.info("Updated play end record, userId={}, songId={}, sessionId={}, duration={}s",
                    userId, songId, playSessionId, effectiveDurationSec);
            return;
        }

        UserSongPlayRecord record = new UserSongPlayRecord()
                .setUserId(userId)
                .setSongId(songId)
                .setPlaySessionId(playSessionId)
                .setPlayedAt(playedAt);
        if (playSessionId == null || playSessionId.isBlank()) {
            userPlayRecordDomainService.saveFullRecord(record);
        } else {
            userPlayRecordDomainService.upsertPlayStartRecord(record);
        }
    }

    /**
     * 统计某用户在指定时间范围内的听歌次数。
     *
     * @param userId    用户 ID，不能为空
     * @param startTime 起始时间，可为空表示不限制
     * @param endTime   结束时间，可为空表示不限制
     * @return 包含统计结果的统一返回对象
     */
    public R getUserPlayCount(Long userId, LocalDateTime startTime, LocalDateTime endTime) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }

        long count = userPlayRecordDomainService.countByUserAndRange(userId, startTime, endTime);
        return R.success("获取用户听歌次数成功", count);
    }

    /**
     * 统计某用户在指定时间范围内，按天分组的听歌次数。
     *
     * @param userId    用户 ID，不能为空
     * @param startTime 起始时间，可为空表示不限制
     * @param endTime   结束时间，可为空表示不限制
     * @return 每日听歌次数 DTO 列表
     */
    public R getUserDailyPlayStats(Long userId, LocalDateTime startTime, LocalDateTime endTime) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }

        List<UserDailyPlayCount> stats =
                userPlayRecordDomainService.listUserDailyStats(userId, startTime, endTime);
        List<UserPlayCountByDateDTO> dtoList = stats.stream()
                .map(stat -> new UserPlayCountByDateDTO()
                        .setStatDate(stat.getStatDate())
                        .setPlayCount(stat.getPlayCount()))
                .collect(Collectors.toList());
        return R.success("获取用户按天听歌次数成功", dtoList);
    }

    /**
     * 获取某位用户在指定时间范围内最常播放的歌曲。
     *
     * @param userId    用户 ID
     * @param dimension 时间维度（TODAY/WEEK/MONTH/TOTAL）
     * @param limit     返回条数
     * @return 歌曲播放次数列表
     */
    public R getUserTopSongs(Long userId, String dimension, Integer limit) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }
        PlayStatDimension statDimension = PlayStatDimension.from(dimension);
        int size = limit != null && limit == 0 ? Integer.MAX_VALUE
                : (limit == null || limit < 0) ? DEFAULT_TOP_LIMIT : Math.min(limit, MAX_TOP_LIMIT);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = statDimension.resolveStart(now);
        LocalDateTime endTime = statDimension.resolveEnd(now);

        List<UserTopSong> songs =
                userPlayRecordDomainService.listTopSongsByUser(userId, startTime, endTime, size);
        List<UserTopSongDTO> dtoList = songs.stream()
                .map(song -> new UserTopSongDTO()
                        .setSongId(song.getSongId())
                        .setPlayCount(song.getPlayCount()))
                .collect(Collectors.toList());
        return R.success("获取用户常听歌曲成功", dtoList);
    }

    public R getUserTopSongsPage(Long userId, String dimension, long offset, int size) {
        if (userId == null) return R.error("用户ID不能为空");
        PlayStatDimension statDimension = PlayStatDimension.from(dimension);
        LocalDateTime now = LocalDateTime.now();
        var songs = userPlayRecordDomainService.topSongsPage(userId,
                statDimension.resolveStart(now), statDimension.resolveEnd(now), offset, size);
        var dtoList = songs.stream().map(song -> new UserTopSongDTO()
                .setSongId(song.getSongId()).setPlayCount(song.getPlayCount())).toList();
        return R.success("获取用户常听歌曲成功", dtoList);
    }

    public long countUserTopSongs(Long userId, String dimension) {
        PlayStatDimension statDimension = PlayStatDimension.from(dimension);
        LocalDateTime now = LocalDateTime.now();
        return userPlayRecordDomainService.countTopSongs(userId,
                statDimension.resolveStart(now), statDimension.resolveEnd(now));
    }

    public R getUserTopSingers(Long userId, int limit) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }
        int size = limit == 0 ? Integer.MAX_VALUE : Math.min(Math.max(limit, 1), MAX_TOP_LIMIT);
        var singers = userPlayRecordDomainService.listTopSingersByUser(userId, size);
        return R.success("获取用户常听歌手成功", singers);
    }

    public R getUserTopSingersPage(Long userId, long offset, int size) {
        if (userId == null) return R.error("用户ID不能为空");
        return R.success("获取用户常听歌手成功",
                userPlayRecordDomainService.topSingersPage(userId, offset, size));
    }

    public long countUserTopSingers(Long userId) {
        return userPlayRecordDomainService.countTopSingers(userId);
    }

    public R getRecentPlays(Long userId, int limit) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }
        int size = limit <= 0 ? DEFAULT_HISTORY_PAGE_SIZE : Math.min(limit, MAX_HISTORY_PAGE_SIZE);
        var records = userPlayRecordDomainService.recentPlaysByUser(userId, size);
        return R.success("获取播放历史成功", records);
    }

    public R getRecentPlaysPage(Long userId, long offset, int size) {
        if (userId == null) return R.error("用户ID不能为空");
        long safeOffset = Math.max(0L, offset);
        int safeSize = Math.min(Math.max(size, 1), MAX_HISTORY_PAGE_SIZE);
        return R.success("获取播放历史成功", userPlayRecordDomainService.recentPlaysPage(userId, safeOffset, safeSize));
    }

    public long countRecentPlays(Long userId) { return userPlayRecordDomainService.countRecentPlays(userId); }

    public R getGlobalTopSongs(int limit) {
        int size = limit == 0 ? Integer.MAX_VALUE : Math.min(Math.max(limit, 1), 50);
        var songs = userPlayRecordDomainService.globalTopSongs(size);
        return R.success("获取全站热门歌曲成功", songs);
    }

    public R getGlobalTopSongsPage(long offset, int size) {
        return R.success("获取全站热门歌曲成功", userPlayRecordDomainService.globalTopSongsPage(offset, size));
    }

    public long countGlobalTopSongs() { return userPlayRecordDomainService.countGlobalTopSongs(); }

    public R getDistinctPlayedSongIds(Long userId) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }
        var songIds = userPlayRecordDomainService.distinctSongIdsByUser(userId);
        return R.success("获取已播放歌曲ID成功", songIds);
    }

    public R getAllUserSongPlayCounts() {
        var data = userPlayRecordDomainService.allUserSongPlayCounts();
        return R.success("获取成功", data);
    }

    public R getUserSongPlayCounts(Long userId) {
        if (userId == null) {
            return R.error("用户ID不能为空");
        }
        var counts = userPlayRecordDomainService.songPlayCountsByUser(userId);
        return R.success("获取成功", counts);
    }
}
