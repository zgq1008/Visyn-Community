package com.telus.visyn.controller;


import com.qcloud.cos.model.COSObject;
import com.qcloud.cos.model.COSObjectInputStream;
import com.qcloud.cos.utils.IOUtils;
import com.telus.visyn.annotation.AuthCheck;
import com.telus.visyn.common.BaseResponse;
import com.telus.visyn.common.ResultUtils;
import com.telus.visyn.constant.UserConstant;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.manager.CosManager;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;

@RestController//转换为json格式
@RequestMapping("/file")
@Slf4j
public class FileController {

    private CosManager cosManager;

    public FileController(CosManager cosManager) {
        this.cosManager = cosManager;
    }

    /**
     * 测试上传文件
     * @return
     */
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @PostMapping("/test/upload")
    public BaseResponse<String> testUploadFile(@RequestParam("file")MultipartFile multipartFile)  {
        //文件目录
        String fileName = multipartFile.getOriginalFilename();
        String filePath=String.format("/test/%s",fileName);
        File file=null;
        try{
            //上传文件
            file=File.createTempFile(filePath,null);
            multipartFile.transferTo(file);
            cosManager.putObject(filePath,file);
            //返回可访问的地址
            return ResultUtils.success(filePath);
        }catch (IOException e){
            log.error("file upload error,filePath=" + filePath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR,"文件上传失败");
        }finally {
            if(file!=null){
                //删除临时文件
                boolean delete = file.delete();
                if(!delete){
                    log.error("file delete error,filePath={}" ,filePath);
                }
            }
        }

    }

    /**
     * 测试下载文件
     * 流式下载
     */
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @GetMapping("/test/download")
    public void testDownloadFile(String filePath, HttpServletResponse response){
        COSObjectInputStream cosObjectInput=null;//输入流
        try {
            COSObject cosObject=cosManager.getObject(filePath);
            cosObjectInput=cosObject.getObjectContent();
            byte[] bytes = IOUtils.toByteArray(cosObjectInput);
            //设置响应头
            response.setContentType("application/octet-stream; charset=UTF-8");//浏览器接收流的形式 知道是下载文件
            response.setHeader("Content-Disposition", "attachment; filename=" + filePath);
            //写入文件
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();//刷新缓冲区
        } catch (IOException e) {
            log.error("file download error,filePath=" + filePath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR,"文件下载失败");
        } finally {
            if (cosObjectInput != null) {
                try {
                    cosObjectInput.close();
                } catch (IOException e) {
                    log.error("Error occurred while closing COSObjectInputStream", e);
                }
            }
        }
    }
}
