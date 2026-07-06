package com.elsevier.st.poc.togglz.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.togglz.core.user.UserProvider;

@RestController
public class HelloController {

    private static final Logger log = LoggerFactory.getLogger(HelloController.class);

    private final UserProvider userProvider;

    public HelloController(UserProvider userProvider) {
        this.userProvider = userProvider;
    }

    @GetMapping(value = "/hello", produces = "text/plain;charset=UTF-8")
    public String hello() {
        // resolve the togglz user up front; the gradual-rollout strategy sees the same name
        // because the provider stashes it as a request attribute
        String user = userProvider.getCurrentUser().getName();
        boolean enabled = Features.HELLO_WORLD.isActive();

        if (enabled) {
            log.info("HELLO_WORLD feature is ENABLED  for user '{}' -> serving the NEW greeting", user);
            return "HELLO_WORLD=ON   user=" + user + "  ->  Hello, brave new world! 🚀\n";
        } else {
            log.info("HELLO_WORLD feature is DISABLED for user '{}' -> serving the old greeting", user);
            return "HELLO_WORLD=OFF  user=" + user + "  ->  Hello.\n";
        }
    }
}
