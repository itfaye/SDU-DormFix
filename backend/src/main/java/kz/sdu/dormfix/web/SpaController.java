package kz.sdu.dormfix.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * When the website is bundled into the API (single-container deployment), any page address of the React app
 * (/requests/12, /schedule...) must answer with index.html so that the browser-side router takes over.
 * API, upload and file addresses are left alone. Without a bundled site there is no index.html and nothing changes.
 */
@Controller
public class SpaController {

    private static final String NOT_API = "(?!api$|uploads$|h2-console$)[^.]+";
    private static final String PART = "[^.]+"; // a file such as /assets/app.js has a dot and is never a page

    @GetMapping({"/{p1:" + NOT_API + "}", "/{p1:" + NOT_API + "}/{p2:" + PART + "}",
            "/{p1:" + NOT_API + "}/{p2:" + PART + "}/{p3:" + PART + "}"})
    public String page() {
        return "forward:/index.html";
    }
}
