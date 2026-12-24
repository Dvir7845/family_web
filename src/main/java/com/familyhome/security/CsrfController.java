package com.familyhome.security;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Security", description = "CSRF token bootstrap endpoint")
public class CsrfController {

    @GetMapping("/csrf")
    @SecurityRequirements
    public CsrfToken getCsrf(@Parameter(hidden = true) CsrfToken token) {
        return token;
    }
}
