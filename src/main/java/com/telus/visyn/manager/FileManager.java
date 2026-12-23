package com.telus.visyn.manager;


import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.telus.visyn.common.ResultUtils;
import com.telus.visyn.config.CosClientConfig;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.model.dto.file.UploadPictureResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * 文件管理类
 * 主要用于文件上传下载等操作
 * 已废弃 改为使用upload包的模板方法
 */
@Slf4j
@Service
@Deprecated
public class FileManager {

    @Resource
    private CosManager cosManager;
    @Resource
    private CosClientConfig cosClientConfig;


    /**
     * 上传图片
     * @param multipartFile
     * @param uploadPathPrefix
     * @return
     */
    public UploadPictureResult uploadPicture(MultipartFile multipartFile,String uploadPathPrefix) {
        //校验图片
        vaildPicture(multipartFile);
        //图片上传地址
        //时间戳+随机UUID+原始文件地址后缀缀
        String uuid= RandomUtil.randomString(16);//生成随机字符串作为文件名
        String originalFilename=multipartFile.getOriginalFilename();//获取原始文件名
        String uploadFilename=String.format("%s_%s.%s", DateUtil.formatDate(new Date()),
                uuid,
                FileUtil.getSuffix(originalFilename)
                );//获取当前日期作为文件名的一部分
        String uploadPath=String.format("/%s/%s",uploadPathPrefix,uploadFilename);//上传路径
        File file=null;
        try{
            //上传文件
            file=File.createTempFile(uploadPath,null);
            multipartFile.transferTo(file);
            PutObjectResult putObjectResult = cosManager.putPictureObject(uploadPath, file);
            //获取图片信息
            ImageInfo imageInfo = putObjectResult.getCiUploadResult().getOriginalInfo().getImageInfo();

            //图片宽高比
            int picWidth=imageInfo.getWidth();
            int picHeight=imageInfo.getHeight();
            double picScale= NumberUtil.round(picWidth*1.0/picHeight,2).doubleValue();

            //封装返回结果
            UploadPictureResult uploadPictureResult=new UploadPictureResult();
            uploadPictureResult.setUrl(cosClientConfig.getHost()+"/"+uploadPath);
            uploadPictureResult.setPicName(FileUtil.mainName(originalFilename));
            uploadPictureResult.setPicSize(FileUtil.size(file));
            uploadPictureResult.setPicWidth(picWidth);
            uploadPictureResult.setPicHeight(picHeight);
            uploadPictureResult.setPicScale(picScale);
            uploadPictureResult.setPicFormat(imageInfo.getFormat());
            //返回可访问的地址
            return uploadPictureResult;
        }catch (IOException e){
            log.error("图片上传到对象存储失败" , e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR,"文件上传失败");
        }finally {
            //临时文件清理
            this.deleteTempFile(file);
        }
    }

    /**
     * 删除临时文件
     * @param file
     */
    public static void deleteTempFile(File file) {
        if(file !=null){
            //删除临时文件
            boolean deleteResult = file.delete();
            if(!deleteResult){
                log.error("file delete error,filePath={}" ,file.getAbsolutePath());//打印文件绝对路径
            }
        }
    }

    /**
     * 校验文件
     * @param multipartFile
     */
    private void vaildPicture(MultipartFile multipartFile) {
        ThrowUtils.throwIf(multipartFile==null, ErrorCode.PARAMS_ERROR,"文件不能为空");
        //1.校验文件大小
        long fileSize=multipartFile.getSize();
        final long ONE_M=1024*1024;//1MB
        ThrowUtils.throwIf(fileSize>2*ONE_M,ErrorCode.PARAMS_ERROR,"文件大小不能超过2MB");
        //2.校验文件后缀 / 类型
        String fileSuffix= FileUtil.getSuffix(multipartFile.getOriginalFilename());
        //允许的文件类型
        final List<String> ALLOW_FORMAT_LIST= Arrays.asList("jpg","jpeg","png","webp");
        ThrowUtils.throwIf(!ALLOW_FORMAT_LIST.contains(fileSuffix),ErrorCode.PARAMS_ERROR,"文件类型错误");
    }
}
