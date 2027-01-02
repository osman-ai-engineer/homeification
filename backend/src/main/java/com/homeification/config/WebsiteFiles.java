package com.homeification.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * How long a browser may keep the website's own files.
 * The files in `assets` have a fingerprint in their name, so a new version has a new name: a browser
 * keeps them for a year. The fonts and the logo change rarely: a day. The page itself is never kept,
 * so a new version shows at once.
 */
@Configuration
public class WebsiteFiles implements WebMvcConfigurer {

    private final String location;

    public WebsiteFiles(@Value("${homeification.static-dir}") String folder) {
        this.location = "file:" + folder + "/";
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**").addResourceLocations(location + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/fonts/**").addResourceLocations(location + "fonts/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
        registry.addResourceHandler("/logo.svg").addResourceLocations(location)
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
