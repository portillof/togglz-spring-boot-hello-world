package com.elsevier.st.poc.togglz.demo;

import org.togglz.core.Feature;
import org.togglz.core.annotation.Label;
import org.togglz.core.context.FeatureContext;

/**
 * Feature catalogue (togglz "enum method"): every flag known to the application
 * is declared here, so the code always compiles against an explicit list of
 * features while their runtime state lives in the database.
 */
public enum Features implements Feature {

    @Label("Hello World Feature")
    HELLO_WORLD;

    public boolean isActive() {
        return FeatureContext.getFeatureManager().isActive(this);
    }
}
