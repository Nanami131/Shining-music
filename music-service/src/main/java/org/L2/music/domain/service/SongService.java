package org.L2.music.domain.service;

import org.L2.common.R;
import org.L2.common.annotation.AutoFill;
import org.L2.common.constant.OperationType;
import org.L2.common.minio.MinioProperties;
import org.L2.common.minio.service.FileNameGenerateService;
import org.L2.common.minio.service.SimpleMinioService;
import org.L2.music.constant.Constants;
import org.L2.music.domain.model.Playlist;
import org.L2.music.domain.model.Singer;
import org.L2.music.domain.model.Song;
import org.L2.music.infrastructure.PlaylistMapper;
import org.L2.music.infrastructure.SingerMapper;
import org.L2.music.infrastructure.SongMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SongService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SongService.class);

    @Autowired
    private SongMapper songMapper;
    @Autowired
    private SingerMapper singerMapper;
    @Autowired
    private PlaylistMapper playlistMapper;
    @Autowired
    private MinioProperties minioProperties;
    @Autowired
    private SimpleMinioService simpleMinioService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private LufsAnalyzer lufsAnalyzer;

    public R getSongInfo(Long songId) {
        // TODO: 可考虑增加热度统计和缓存
        try {
            Song song = songMapper.selectById(songId);
            if (song == null) {
                return R.error("歌曲不存在");
            }
            return R.success("获取歌曲信息成功", song);
        } catch (Exception e) {
            return R.error("获取歌曲信息失败" + e.getMessage());
        }
    }

    public R getSingerSongs(Long singerId) {
        try {
            List<Song> songs = songMapper.query(new Song().setArtistId(singerId));
            return R.success("获取歌手歌曲成功", songs);
        } catch (Exception e) {
            return R.error("获取歌手歌曲失败" + e.getMessage());
        }
    }

    public R getSingerSongsPage(Long singerId, long offset, int size) {
        return R.success("获取歌手歌曲成功", songMapper.selectSingerSongsPage(singerId, offset, size));
    }

    public long countSingerSongs(Long singerId) {
        return songMapper.countSingerSongs(singerId);
    }

    public R getPlaylistSongs(Long playlistId) {
        try {
            String key = "playlist:" + playlistId;
            Set<String> songIdSet = stringRedisTemplate.opsForZSet().range(key, 0, -1);
            if (songIdSet == null || songIdSet.isEmpty()) {
                return R.success("获取歌单歌曲成功", new ArrayList<>());
            }
            List<Long> orderedIds = new ArrayList<>();
            for (String idStr : songIdSet) {
                try {
                    orderedIds.add(Long.valueOf(idStr));
                } catch (NumberFormatException ignored) {
                }
            }
            if (orderedIds.isEmpty()) {
                return R.success("获取歌单歌曲成功", new ArrayList<>());
            }
            List<Song> batchResult = songMapper.selectByIds(orderedIds);
            Map<Long, Song> songMap = new java.util.LinkedHashMap<>();
            for (Song song : batchResult) {
                songMap.put(song.getId(), song);
            }
            List<Song> songs = new ArrayList<>();
            for (Long id : orderedIds) {
                Song song = songMap.get(id);
                if (song != null) {
                    songs.add(song);
                }
            }
            return R.success("获取歌单歌曲成功", songs);
        } catch (Exception e) {
            return R.error("获取歌单歌曲失败" + e.getMessage());
        }
    }

    public R getPlaylistSongsPage(Long playlistId, long offset, int size) {
        try {
            Set<String> ids = stringRedisTemplate.opsForZSet()
                    .range("playlist:" + playlistId, offset, offset + size - 1L);
            if (ids == null || ids.isEmpty()) return R.success("获取歌单歌曲成功", List.of());
            List<Long> orderedIds = new ArrayList<>();
            for (String id : ids) {
                try { orderedIds.add(Long.valueOf(id)); }
                catch (NumberFormatException ignored) { }
            }
            if (orderedIds.isEmpty()) return R.success("获取歌单歌曲成功", List.of());
            Map<Long, Song> byId = new java.util.HashMap<>();
            for (Song song : songMapper.selectByIds(orderedIds)) byId.put(song.getId(), song);
            List<Song> songs = new ArrayList<>();
            for (Long id : orderedIds) {
                Song song = byId.get(id);
                if (song != null) songs.add(song);
            }
            return R.success("获取歌单歌曲成功", songs);
        } catch (Exception e) {
            return R.error("获取歌单歌曲失败" + e.getMessage());
        }
    }

    public long countPlaylistSongs(Long playlistId) {
        Long count = stringRedisTemplate.opsForZSet().zCard("playlist:" + playlistId);
        return count == null ? 0L : count;
    }

    public R uploadSong(Long id, MultipartFile file) {
        if (songMapper.selectById(id) == null) {
            return R.error("歌曲不存在");
        }
        String originalFilename = file.getOriginalFilename();
        String fileName = FileNameGenerateService.defineNamePath(originalFilename, "/song/", id, 5);
        String fileUrl = minioProperties.getEndpoint() + "/" + minioProperties.getBucketName() + fileName;
        Song song = new Song().setId(id).setFileUrl(fileUrl).setUpdatedAt(LocalDateTime.now());

        Float lufs = lufsAnalyzer.measure(file);
        if (lufs != null) {
            song.setLufs(lufs);
            Float avgLufs = songMapper.selectAvgLufs();
            if (avgLufs != null) {
                float gain = Math.round((avgLufs - lufs) * 100f) / 100f;
                song.setVolumeGain(gain);
            }
        }

        String result = simpleMinioService.uploadFile(file, fileName);
        if (!"上传成功".equals(result)) {
            return R.error(result);
        }
        try {
            int rows = songMapper.update(song);
            if (rows == 0) {
                try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
                return R.error("数据库更新0行，歌曲可能已被删除");
            }
        } catch (Exception e) {
            try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
            return R.error("数据库更新失败" + e.getMessage());
        }

        return R.success("歌曲上传成功", fileUrl);
    }

    public R uploadSongAvatar(Long id, MultipartFile file) {
        if (songMapper.selectById(id) == null) {
            return R.error("歌曲不存在");
        }
        String originalFilename = file.getOriginalFilename();
        String fileName = FileNameGenerateService.defineNamePath(originalFilename, "/song/cover/", id, 5);
        String avatarUrl = minioProperties.getEndpoint() + "/" + minioProperties.getBucketName() + fileName;
        Song song = new Song()
                .setId(id)
                .setUpdatedAt(LocalDateTime.now())
                .setCoverUrl(avatarUrl);
        String result = simpleMinioService.uploadFile(file, fileName);
        if (!"上传成功".equals(result)) {
            return R.error(result);
        }
        try {
            int rows = songMapper.update(song);
            if (rows == 0) {
                try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
                return R.error("数据库更新0行，歌曲可能已被删除");
            }
        } catch (Exception e) {
            try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
            return R.error("数据库更新失败" + e.getMessage());
        }

        return R.success("封面修改成功", avatarUrl);
    }

    @AutoFill(OperationType.INSERT)
    public R createSong(Song song) {
        if (song.getTitle() == null || song.getTitle().isBlank()) {
            return R.error("歌曲名称不能为空");
        }
        try {
            if (song.getArtistId() != null) {
                Singer singer = singerMapper.selectById(song.getArtistId());
                if (singer == null) {
                    return R.error("对应歌手不存在");
                }
            }
            if (song.getAlbumId() != null) {
                Playlist playlist = playlistMapper.selectById(song.getAlbumId());
                if (playlist == null || playlist.getType() != Constants.ALBUM) {
                    return R.error("对应专辑不存在");
                }
            }
            songMapper.insert(song
                    .setStatus((byte) 1)
                    .setRandomEnabled((byte) 1));
            return R.success("创建歌曲成功", song);
        } catch (Exception e) {
            return R.error("创建歌曲失败" + e.getMessage());
        }
    }

    public R updateDuration(Long songId, Integer duration) {
        try {
            Song existing = songMapper.selectById(songId);
            if (existing == null) {
                return R.error("歌曲不存在");
            }
            if (existing.getDuration() != null && existing.getDuration() > 0) {
                return R.success("歌曲时长已存在，跳过更新", existing.getDuration());
            }
            Song update = new Song()
                    .setId(songId)
                    .setDuration(duration)
                    .setUpdatedAt(LocalDateTime.now());
            songMapper.update(update);
            return R.success("更新时长成功", duration);
        } catch (Exception e) {
            return R.error("更新时长失败: " + e.getMessage());
        }
    }

    public List<Song> listSongs() {
        Song filter = new Song();
        filter.setStatus((byte) 1);
        return songMapper.query(filter);
    }

    public List<Song> listSongsByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return songMapper.selectByIds(ids);
    }

    public List<Song> listSongsPage(long offset, int size) {
        return songMapper.selectPageActive(offset, size);
    }

    public long countActiveSongs() {
        return songMapper.countActive();
    }

    public List<Song> listRandomEnabledSongs() {
        Song filter = new Song()
                .setStatus((byte) 1)
                .setRandomEnabled((byte) 1);
        return songMapper.query(filter);
    }

    public R updateRandomEnabled(Long songId, boolean enabled) {
        Song existing = songMapper.selectById(songId);
        if (existing == null) {
            return R.error("歌曲不存在");
        }
        Song update = new Song()
                .setId(songId)
                .setRandomEnabled(enabled ? (byte) 1 : (byte) 0)
                .setUpdatedAt(LocalDateTime.now());
        songMapper.update(update);
        return R.success(enabled ? "歌曲已启用" : "歌曲已禁用", update);
    }

    public R updateSongStatus(Long songId, byte status) {
        Song existing = songMapper.selectById(songId);
        if (existing == null) {
            return R.error("歌曲不存在");
        }
        Song update = new Song()
                .setId(songId)
                .setStatus(status)
                .setUpdatedAt(LocalDateTime.now());
        songMapper.update(update);
        return R.success(status == 1 ? "歌曲已启用" : "歌曲已禁用", songId);
    }

    /**
     * 以库均值 LUFS 为目标重新计算所有已测 LUFS 歌曲的 volume_gain。
     *
     * @return 受影响的行数；库中无 LUFS 数据时返回 -1
     */
    public int recalcVolumeGain() {
        Float avgLufs = songMapper.selectAvgLufs();
        if (avgLufs == null) {
            return -1;
        }
        log.info("Recalculating volume_gain with target LUFS = {}", avgLufs);
        return songMapper.recalcVolumeGain(avgLufs);
    }
}
