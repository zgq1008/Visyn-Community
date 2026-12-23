package com.telus.visyn.manager.upload;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.CIObject;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.qcloud.cos.model.ciModel.persistence.ProcessResults;
import com.telus.visyn.config.CosClientConfig;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.manager.CosManager;
import com.telus.visyn.model.dto.file.UploadPictureResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import java.io.File;
import java.io.IOException;
import java.util.Date;
import java.util.List;

/**
 * 如片上传模板
 */
@Slf4j
public abstract class PictureUploadTemplate {
    @Resource
    private CosManager cosManager;
    @Resource
    private CosClientConfig cosClientConfig;


    /**
     * 上传图片
     *
     * @param inputSource
     * @param uploadPathPrefix
     * @return
     */
    public UploadPictureResult uploadPicture(Object inputSource, String uploadPathPrefix) {
        //1.校验图片
        validPicture(inputSource);
        String originalFilename = getOriginalFilename(inputSource);
        File file=null;
        try{
            //2.创建临时文件 获取文件到服务器
            file=File.createTempFile("picture_upload_", ".tmp");
            //处理文件来源
            processFile(inputSource,file);
            validateProcessedFile(inputSource, file);
            //3.图片上传地址：时间戳 + 随机字符串 + 实际格式后缀
            String uuid = RandomUtil.randomString(16);
            String suffix = getFileSuffix(inputSource, originalFilename, file);
            String uploadFilename = String.format("%s_%s.%s", DateUtil.formatDate(new Date()), uuid, suffix);
            String uploadPath = String.format("%s/%s", uploadPathPrefix, uploadFilename);
            //4.上传文件到对象存储
            PutObjectResult putObjectResult = cosManager.putPictureObject(uploadPath, file);
            //5.获取图片信息
            ImageInfo imageInfo = putObjectResult.getCiUploadResult().getOriginalInfo().getImageInfo();
            //获取到图片处理结果
            ProcessResults processResults = putObjectResult.getCiUploadResult().getProcessResults();
            List<CIObject> ciObjects = processResults.getObjectList();
            if(CollUtil.isNotEmpty(ciObjects)){
                CIObject compressObject = ciObjects.get(0);
                //缩略图默认等于压缩图，如果有第二个对象则为缩略图
                CIObject thumbnailCi=compressObject;
                //获取压缩之后得到的文件信息
                if(ciObjects.size()>1){
                    thumbnailCi = ciObjects.get(1);
                }
                //封装压缩图的返回结果
                return buildResult(originalFilename,compressObject, thumbnailCi,imageInfo);
            }
            //6.构建上传结果
            UploadPictureResult result = buildResult(imageInfo, uploadPath, originalFilename, file);
            result.setObjectKey(uploadPath);
            return result;
        }catch (IOException e){
            log.error("图片上传到对象存储失败" , e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR,"文件上传失败");
        }finally {
            //临时文件清理
            this.deleteTempFile(file);
        }
    }

    /**
     * 封装压缩图的返回结果
     * @param originalFilename
     * @param compressObject
     * @param thumbnailCi
     * @param imageInfo
     * @return
     */
    private UploadPictureResult buildResult(String originalFilename, CIObject compressObject, CIObject thumbnailCi,ImageInfo imageInfo) {
        //图片宽高比
        int picWidth= compressObject.getWidth();
        int picHeight= compressObject.getHeight();
        double picScale= NumberUtil.round(picWidth*1.0/picHeight,2).doubleValue();

        //封装返回结果
        UploadPictureResult uploadPictureResult=new UploadPictureResult();
        //设置压缩图地址
        uploadPictureResult.setUrl(cosClientConfig.getHost()+"/"+ compressObject.getKey());
        uploadPictureResult.setPicName(FileUtil.mainName(originalFilename));
        uploadPictureResult.setPicSize(compressObject.getSize().longValue());
        uploadPictureResult.setPicWidth(picWidth);
        uploadPictureResult.setPicHeight(picHeight);
        uploadPictureResult.setPicScale(picScale);
        uploadPictureResult.setPicColor(imageInfo.getAve());
        uploadPictureResult.setPicSize(compressObject.getSize().longValue());
        //设置压缩图格式
        uploadPictureResult.setPicFormat(compressObject.getFormat());
        //设置缩略图地址
        uploadPictureResult.setThumbnailUrl(cosClientConfig.getHost()+"/"+thumbnailCi.getKey());
        //返回可访问的地址
        return uploadPictureResult;
    }

    /**
     * 构建上传结果
     * @param imageInfo
     * @param uploadPath
     * @param originalFilename
     * @param file
     * @return
     */
    private UploadPictureResult buildResult(ImageInfo imageInfo, String uploadPath, String originalFilename, File file) {
        //图片宽高比
        int picWidth= imageInfo.getWidth();
        int picHeight= imageInfo.getHeight();
        double picScale= NumberUtil.round(picWidth*1.0/picHeight,2).doubleValue();

        //封装返回结果
        UploadPictureResult uploadPictureResult=new UploadPictureResult();
        uploadPictureResult.setUrl(cosClientConfig.getHost()+"/"+ uploadPath);
        uploadPictureResult.setPicName(FileUtil.mainName(originalFilename));
        uploadPictureResult.setPicSize(FileUtil.size(file));
        uploadPictureResult.setPicWidth(picWidth);
        uploadPictureResult.setPicHeight(picHeight);
        uploadPictureResult.setPicScale(picScale);
        uploadPictureResult.setPicFormat(imageInfo.getFormat());
        uploadPictureResult.setPicColor(imageInfo.getAve());
        //返回可访问的地址
        return uploadPictureResult;
    }

    /**
     * 校验输入源(本地文件或URL)
     * @param inputSource
     */
    protected abstract void validPicture(Object inputSource);

    /**
     * 获取原始文件名
     * @param inputSource
     * @return
     */
    protected abstract String getOriginalFilename(Object inputSource);

    /**
     * 处理文件来源，将输入源转换为临时文件
     * @param inputSource
     * @param file
     * @throws IOException
     */
    protected abstract void processFile(Object inputSource, File file) throws IOException;

    /**
     * 文件落盘后的校验钩子。远程图片在此校验真实内容、尺寸和格式。
     */
    protected void validateProcessedFile(Object inputSource, File file) {
    }

    /**
     * 以实际文件内容确定远程文件后缀；本地上传默认沿用原文件名后缀。
     */
    protected String getFileSuffix(Object inputSource, String originalFilename, File file) {
        String suffix = FileUtil.getSuffix(originalFilename);
        return suffix == null || suffix.isBlank() ? "jpg" : suffix.toLowerCase();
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

}
