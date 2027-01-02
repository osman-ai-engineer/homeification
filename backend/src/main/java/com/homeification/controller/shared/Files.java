package com.homeification.controller.shared;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.repository.sales.PhotoRepository.Stored;
import com.homeification.service.sales.HomeCheckService.Sent;
import com.homeification.service.shared.FileKind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/** How files come in from a form, and how a saved file goes out to someone who may read it. */
public final class Files {

    private Files() {
    }

    /** The files of an upload, with the names they were given. What they really are is checked by the service. */
    public static List<Sent> sent(List<MultipartFile> files) {
        List<Sent> sent = new ArrayList<>();
        for (MultipartFile file : files == null ? List.<MultipartFile>of() : files) {
            try {
                sent.add(new Sent(file.getOriginalFilename(), file.getBytes()));
            } catch (IOException e) {
                throw new Refused("We couldn't read one of the files. Please try again.");
            }
        }
        return sent;
    }

    /** The room a photo is in, or nothing when the form left it empty. */
    public static Long room(String roomId) {
        if (roomId == null || roomId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(roomId.strip());
        } catch (NumberFormatException e) {
            throw new Refused("Choose one of the rooms on the list.");
        }
    }

    /**
     * Serves a file as the kind we found in its first bytes when it was saved. The browser may not
     * guess another kind, may run nothing in it, and keeps no copy: it is a customer's private file.
     * A photo is shown on the page. A document is downloaded, never opened inside our website.
     */
    public static ResponseEntity<byte[]> serve(Stored file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header(HttpHeaders.CONTENT_DISPOSITION, (FileKind.isPhoto(file.contentType())
                        ? ContentDisposition.inline() : ContentDisposition.attachment())
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(file.content());
    }
}
