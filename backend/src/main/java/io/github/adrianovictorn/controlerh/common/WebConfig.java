package io.github.adrianovictorn.controlerh.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;

/** Páginas serializadas como DTO estável ({@code content} + {@code page}), não como a classe interna {@code PageImpl}. */
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO)
public class WebConfig {
}
