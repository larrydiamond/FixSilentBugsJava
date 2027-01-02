package com.ldiamond.fixsilentbugs;

import com.ldiamond.archunittest.ArchitectureUnitTest;
import org.junit.jupiter.api.Test;

/**
 * Holds this project's own code to the ArchitectureUnitTests rules whose violations its recipes fix.
 */
class ArchitectureUnitTests {

    @Test
    void runArchitectureTests() {
        ArchitectureUnitTest.testArchitecture("com.ldiamond.fixsilentbugs");
    }
}
