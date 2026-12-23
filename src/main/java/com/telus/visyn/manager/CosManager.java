package com.telus.visyn.manager;


import cn.hutool.core.io.FileUtil;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.model.*;
import com.qcloud.cos.model.ciModel.persistence.PicOperations;
import com.telus.visyn.config.CosClientConfig;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * COS 对象存储管理类
 * 通用类
 */
@Component
public class CosManager {
    @Resource
    private COSClient cosClient;
    @Resource
    private CosClientConfig cosClientConfig;

    /**
     * 上传文件到 COS
     * @param key 唯一键
     * @param file
     * @return
     */
    public PutObjectResult putObject(String key, File file){
        PutObjectRequest putObjectRequest=new PutObjectRequest(cosClientConfig.getBucket(),key,file);
        return cosClient.putObject(putObjectRequest);

    }

    /**
     * 下载文件
     * @param key 唯一键
     * @return
     */
    public COSObject getObject(String key){
        GetObjectRequest getObjectRequest=new GetObjectRequest(cosClientConfig.getBucket(),key);
        return cosClient.getObject(getObjectRequest);
    }

    /**
     * 上传并解析文件
     */
    public PutObjectResult putPictureObject(String key, File file){
        PutObjectRequest putObjectRequest=new PutObjectRequest(cosClientConfig.getBucket(),key,file);
        //对图片进行处理 使用腾讯的数据万象
        PicOperations picOperations = new PicOperations();
        // 1.表示原图
        picOperations.setIsPicInfo(1);

        // 2.设置图片处理规则
        List<PicOperations.Rule> rules = new ArrayList<>();

        // 图片压缩转成webp格式 修改后缀为.webp
         String webpKey = FileUtil.mainName(key)+".webp";
         PicOperations.Rule compressRule = new PicOperations.Rule();
         compressRule.setFileId(webpKey);
         compressRule.setBucket(cosClientConfig.getBucket());
         compressRule.setRule("imageMogr2/format/webp");
         rules.add(compressRule);

        //缩略图处理  仅对大于20kb的图片处理
        if(file.length()>2*1024){
            PicOperations.Rule thumbnailRule= new PicOperations.Rule();
            //拼接缩略图的路径
            String thumbnailKey = FileUtil.mainName(key)+"_thumbnail"+FileUtil.getSuffix(key);
            thumbnailRule.setFileId(thumbnailKey);
            thumbnailRule.setBucket(cosClientConfig.getBucket());
            thumbnailRule.setRule(String.format("imageMogr2/thumbnail/%sx%s>",256,256));
            rules.add(thumbnailRule);
        }

        //构造处理参数
        picOperations.setRules(rules);
        putObjectRequest.setPicOperations(picOperations);
        return cosClient.putObject(putObjectRequest);

    }

    /**
     * 上传成功但数据库保存失败时，补偿删除对象存储文件。
     */
    public void deleteObject(String key) {
        cosClient.deleteObject(cosClientConfig.getBucket(), key);
    }


    /**
     * 删除对象
     */
    public void deleteObjects(String key) {
        cosClient.deleteObject(cosClientConfig.getBucket(), key);

    }

    /**
     * 上传原始文件 明确设置文件类型ContentType
     * 不用生成图库记录和webp转换
     */
    public PutObjectResult putObject(String key,File file,String contentType){
        //key：存储桶存储路径 file：本地上传的file对象
        ObjectMetadata metadata = new ObjectMetadata();//COS对象元数据 存放文件附属信息
        metadata.setContentType(contentType);
        metadata.setContentLength(file.length());

        PutObjectRequest putObjectRequest=new PutObjectRequest(cosClientConfig.getBucket(),key,file);
        putObjectRequest.setMetadata(metadata);
        return cosClient.putObject(putObjectRequest);//上传文件 返回上传结果对象
    }

    /**
     * 查询对象元数据 用于确认头像文件存在·
     */
    public ObjectMetadata getObjectMetadata(String key) {
        return cosClient.getObjectMetadata(cosClientConfig.getBucket(), key);
    }
}

