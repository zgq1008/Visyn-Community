package com.telus.visyn.service;

import com.telus.visyn.exception.DuplicatePictureSourceException;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.mapper.PictureMapper;
import com.telus.visyn.model.entity.Picture;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 单张批量图片的数据库操作，保证每张图片使用独立事务。
 */
@Service
public class PictureBatchPersistenceService {

    @Resource
    private PictureMapper pictureMapper;

    public boolean existsBySourceUrlHash(String sourceUrlHash) {
        return pictureMapper.countBySourceUrlHash(sourceUrlHash) > 0;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveOne(Picture picture) {
        try {
            if (pictureMapper.insert(picture) != 1) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "图片记录保存失败");
            }
        } catch (DuplicateKeyException e) {
            throw new DuplicatePictureSourceException();
        }
    }
}
