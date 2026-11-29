package com.whatsapp.controller;

import com.whatsapp.dto.MediaUploadResponse;
import com.whatsapp.service.StorageService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/media")
public class MediaController {

    private final StorageService storageService;

    public MediaController(StorageService storageService) {
        this.storageService = storageService;
    }

    // POST /media/upload
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MediaUploadResponse uploadMedia(@RequestParam("file") MultipartFile file) {
        String storedFilename = storageService.store(file);
        String fileUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/media/")
                .path(storedFilename)
                .toUriString();

        MediaUploadResponse response = new MediaUploadResponse();
        response.setFileName(storedFilename);
        response.setUrl(fileUrl);
        response.setContentType(file.getContentType());
        response.setSize(file.getSize());
        return response;
    }

    // GET /media/{fileName}
    @GetMapping("/{fileName:.+}")
    public ResponseEntity<Resource> serveMedia(@PathVariable String fileName) {
        Resource resource = storageService.loadAsResource(fileName);
        MediaType mediaType = MediaTypeFactory.getMediaType(resource)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                .body(resource);
    }
}
