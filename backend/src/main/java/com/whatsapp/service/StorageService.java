package com.whatsapp.service;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Abstraction for storing and retrieving uploaded media files.
 */
public interface StorageService {

    String store(MultipartFile file);

    Resource loadAsResource(String filename);
}
