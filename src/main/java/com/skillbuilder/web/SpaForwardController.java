package com.skillbuilder.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the frontend for its own page addresses, so that opening one directly works. */
@Controller
class SpaForwardController {

    @GetMapping({"/skills", "/goal", "/learning", "/login/confirm"})
    String index() {
        return "forward:/index.html";
    }
}
