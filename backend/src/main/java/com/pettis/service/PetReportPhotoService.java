package com.pettis.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Photo upload for Lost &amp; Found reports. Delegates to the shared PhotoStorageService, so the same type
 * checks (JPG, PNG, WEBP, GIF), the 5 MB limit, Cloudinary and the local fallback all apply unchanged.
 */
@Service
public class PetReportPhotoService {

    private final PhotoStorageService photos;

    public PetReportPhotoService(PhotoStorageService photos) {
        this.photos = photos;
    }

    public String upload(MultipartFile file) {
        return photos.store(file);
    }
}
