package kz.sdu.dormfix.web;

import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.service.FileStorageService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {

    private static final int MAX_FILES = 5;

    private final FileStorageService storage;

    public UploadController(FileStorageService storage) {
        this.storage = storage;
    }

    @PostMapping
    public List<String> upload(@RequestParam("files") List<MultipartFile> files) {
        if (files.size() > MAX_FILES) throw ApiException.badRequest("Up to " + MAX_FILES + " photos at a time");
        return files.stream().map(storage::store).toList();
    }
}