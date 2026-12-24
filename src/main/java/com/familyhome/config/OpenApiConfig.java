package com.familyhome.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;

@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic")
@OpenAPIDefinition(
        info =
                @Info(
                        title = "Family Home API",
                        version = "1.0",
                        description =
                                "REST API for household tasks, weekly statistics, shopping lists, events, member management, and vehicle bookings. Use Authorize (HTTP Basic) to test GET endpoints; mutating endpoints also require a CSRF token from GET /csrf in the X-CSRF-TOKEN header."),
        security = @SecurityRequirement(name = "basicAuth"))
public class OpenApiConfig {}
