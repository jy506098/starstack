package com.starstack.config;

import com.starstack.security.AuthInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.charset.StandardCharsets;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private AuthInterceptor authInterceptor;

    /**
     * 把数据目录下的 public/ 暴露成静态资源。
     *
     * MC 客户端要从这里下载选择器 NPC 的皮肤 PNG（profile 的 textures 属性
     * 里的 url 字段）。spring.web.resources.static-locations 在 Spring Boot 3
     * 下多位置时行为不稳定，所以显式注册一个 ResourceHandler 更可靠。
     * 路径由 STARSTACK_DATA_DIR 环境变量决定，默认 ./data。
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // jpackage 用 -DSTARSTACK_DATA_DIR=... 传参（系统属性），不是环境变量，
        // 两种都读，否则安装版会读错目录导致静态资源 404。
        String dataDir = System.getProperty("STARSTACK_DATA_DIR");
        if (dataDir == null || dataDir.isBlank()) dataDir = System.getenv("STARSTACK_DATA_DIR");
        if (dataDir == null || dataDir.isBlank()) dataDir = "./data";
        java.nio.file.Path pub = java.nio.file.Paths.get(dataDir).toAbsolutePath()
                .normalize().resolve("public");
        registry.addResourceHandler("/public/**")
                .addResourceLocations(pub.toUri().toString());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/login", "/register", "/logout",
                        "/", "/index",
                        "/css/**", "/js/**", "/images/**", "/avatars/**", "/webp/**",
                        "/public/**",
                        "/api/desktop/login", "/api/desktop/register", "/api/desktop/mc", "/api/desktop/posts",
                        "/favicon.png", "/favicon.ico",
                        "/error"
                );
    }

    /**
     * Force UTF-8 request/response encoding — Tomcat's default is ISO-8859-1
     * which mangles CJK form data.
     */
    @Bean
    public FilterRegistrationBean<CharacterEncodingFilter> starstackEncodingFilter() {
        CharacterEncodingFilter f = new CharacterEncodingFilter(StandardCharsets.UTF_8.name(), true, true);
        FilterRegistrationBean<CharacterEncodingFilter> reg = new FilterRegistrationBean<>(f);
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return reg;
    }
}