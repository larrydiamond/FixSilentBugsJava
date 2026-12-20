package com.ldiamond.fixsilentbugs;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Annotations whose behaviour Spring applies through a proxy around the bean, mirroring the lists in ArchitectureUnitTests.
 */
final class SpringProxiedAnnotations {

    /**
     * The annotations checked by {@code SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC}.
     */
    static final List<String> MUST_BE_OVERRIDABLE = Collections.unmodifiableList(Arrays.asList(
            "org.springframework.transaction.annotation.Transactional",
            "jakarta.transaction.Transactional",
            "org.springframework.scheduling.annotation.Async",
            "org.springframework.cache.annotation.Cacheable",
            "org.springframework.cache.annotation.CachePut",
            "org.springframework.cache.annotation.CacheEvict",
            "org.springframework.cache.annotation.Caching",
            "org.springframework.resilience.annotation.Retryable",
            "org.springframework.resilience.annotation.ConcurrencyLimit",
            "org.springframework.retry.annotation.Retryable",
            "org.springframework.retry.annotation.Recover",
            "org.springframework.security.access.prepost.PreAuthorize",
            "org.springframework.security.access.prepost.PostAuthorize",
            "org.springframework.security.access.prepost.PreFilter",
            "org.springframework.security.access.prepost.PostFilter",
            "org.springframework.security.access.annotation.Secured",
            "jakarta.annotation.security.RolesAllowed",
            "jakarta.annotation.security.PermitAll",
            "jakarta.annotation.security.DenyAll",
            "io.micrometer.core.annotation.Timed",
            "io.micrometer.core.annotation.Counted",
            "io.micrometer.observation.annotation.Observed"));

    /**
     * The annotations checked by {@code SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS}.
     */
    static final List<String> SELF_INVOCATION = Collections.unmodifiableList(Arrays.asList(
            "org.springframework.transaction.annotation.Transactional",
            "org.springframework.cache.annotation.Cacheable",
            "org.springframework.cache.annotation.CachePut",
            "org.springframework.cache.annotation.CacheEvict",
            "org.springframework.cache.annotation.Caching",
            "org.springframework.scheduling.annotation.Async",
            "org.springframework.security.access.prepost.PreAuthorize",
            "org.springframework.security.access.prepost.PostAuthorize",
            "org.springframework.security.access.annotation.Secured"));

    private SpringProxiedAnnotations() {
    }
}
