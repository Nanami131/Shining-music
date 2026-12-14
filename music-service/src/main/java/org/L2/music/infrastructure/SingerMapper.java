package org.L2.music.infrastructure;

import org.L2.music.domain.model.Singer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface SingerMapper {
    Singer selectById(Long id);

    List<Singer> selectByIds(@Param("ids") Collection<Long> ids);

    int insert(Singer singer);

    int update(Singer singer);

    int deleteById(Long id);

    List<Singer> query(Singer singer);

    List<Singer> selectPage(@Param("offset") long offset, @Param("size") Integer size, @Param("search") String search);

    long countAll(@Param("search") String search);
}
