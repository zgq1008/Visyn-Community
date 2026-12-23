package com.telus.visyn.mapper;

import com.telus.visyn.model.entity.Picture;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
* @author ASUS
* @description 针对表【picture(图片)】的数据库操作Mapper
* @createDate 2026-08-29 09:18:24
* @Entity com.telus.visyn.model.entity.Picture
*/
public interface PictureMapper extends BaseMapper<Picture> {

    /**
     * 不应用逻辑删除条件：唯一索引也会阻止与已逻辑删除记录重复的来源。
     */
    @Select("SELECT COUNT(*) FROM picture WHERE source_url_hash = #{sourceUrlHash}")
    long countBySourceUrlHash(@Param("sourceUrlHash") String sourceUrlHash);
}




