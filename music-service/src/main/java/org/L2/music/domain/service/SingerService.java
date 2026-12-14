package org.L2.music.domain.service;


import org.L2.common.R;
import org.L2.common.annotation.AutoFill;
import org.L2.common.constant.OperationType;
import org.L2.common.minio.MinioProperties;
import org.L2.common.minio.service.FileNameGenerateService;
import org.L2.common.minio.service.SimpleMinioService;
import org.L2.music.domain.model.Singer;
import org.L2.music.infrastructure.SingerMapper;
import org.L2.music.infrastructure.SongMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Service
public class SingerService {

    @Autowired
    private SingerMapper singerMapper;
    @Autowired
    private SongMapper songMapper;
    @Autowired
    private MinioProperties minioProperties;
    @Autowired
    private SimpleMinioService simpleMinioService;

    /**
     * 获取歌手信息
     */
    public R getSingerInfo(Long singerId) {
        try {
            Singer singer = singerMapper.selectById(singerId);
            if (singer == null) {
                return R.error("歌手不存在");
            }
            return R.success("获取歌手信息成功", singer);
        } catch (Exception e) {
            return R.error("获取歌手信息失败" + e.getMessage());
        }
    }

    /**
     * 创建歌手
     */
    @AutoFill(OperationType.INSERT)
    public R createSinger(Singer singer) {
        if (singer.getName() == null || singer.getName().isBlank()) {
            return R.error("歌手名称不能为空");
        }
        if (singer.getStatus() == null) {
            singer.setStatus((byte) 1);
        }
        if (singer.getSex() == null) {
            singer.setSex((byte) 0);
        }
        try {
            if (singer.getUserId() != null) {
                List<Singer> existing = singerMapper.query(new Singer().setUserId(singer.getUserId()));
                if (existing != null && !existing.isEmpty()) {
                    return R.error("该用户已绑定歌手");
                }
            }
            singerMapper.insert(singer);
            return R.success("创建歌手成功", singer);
        } catch (Exception e) {
            return R.error("创建歌手失败" + e.getMessage());
        }
    }

    /**
     * 更新歌手资料（不包含头像）
     */
    @AutoFill(OperationType.UPDATE)
    public R updateSinger(Singer singer) {
        if (singer.getId() == null) {
            return R.error("非法请求");
        }
        if (singerMapper.selectById(singer.getId()) == null) {
            return R.error("歌手不存在");
        }
        singer.setAvatarUrl(null);
        try {
            singerMapper.update(singer);
            return R.success("更新歌手成功");
        } catch (Exception e) {
            return R.error("更新歌手失败" + e.getMessage());
        }
    }

    /**
     * 删除歌手（级联删除其歌曲）
     */
    @Transactional
    public void deleteSinger(Long singerId) {
        singerMapper.deleteById(singerId);
        songMapper.deleteBySingerId(singerId);
    }

    /**
     * 更新歌手头像
     */
    public R updateSingerAvatar(Long id, MultipartFile file) {
        if (singerMapper.selectById(id) == null) {
            return R.error("歌手不存在");
        }
        String originalFilename = file.getOriginalFilename();
        String fileName = FileNameGenerateService.defineNamePath(originalFilename, "/singer/avator/", id, 5);
        String avatarUrl = minioProperties.getEndpoint() + "/" + minioProperties.getBucketName() + fileName;
        Singer singer = new Singer()
                .setId(id)
                .setUpdatedAt(LocalDateTime.now())
                .setAvatarUrl(avatarUrl);
        String result = simpleMinioService.uploadFile(file, fileName);
        if (!"上传成功".equals(result)) {
            return R.error(result);
        }
        try {
            int rows = singerMapper.update(singer);
            if (rows == 0) {
                try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
                return R.error("数据库更新0行，歌手可能已被删除");
            }
        } catch (Exception e) {
            try { simpleMinioService.deleteFile(fileName); } catch (Exception ignored) {}
            return R.error("数据库更新失败" + e.getMessage());
        }

        return R.success("头像修改成功", avatarUrl);
    }

    public Singer getSingerById(Long id) {
        return singerMapper.selectById(id);
    }

    public List<Singer> listSingersByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return singerMapper.selectByIds(ids);
    }

    public List<Singer> listSingers() {
        return singerMapper.query(new Singer());
    }

    public List<Singer> listSingersPage(long offset, int size) {
        return singerMapper.selectPage(offset, size, null);
    }

    public List<Singer> searchSingers(long offset, Integer size, String search) {
        return singerMapper.selectPage(offset, size, search);
    }

    public long countSingers(String search) {
        return singerMapper.countAll(search);
    }

    public long countSingers() {
        return singerMapper.countAll(null);
    }
}
