package com.lsms.catalog;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Service types and pricing. Staff can read; only the Shop Manager can change prices (FR-002, FR-006). */
@RestController
@RequestMapping("/api/services")
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
    public List<ServiceType> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return catalog.list(activeOnly);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public ServiceType create(@Valid @RequestBody ServiceTypeRequest req) {
        return catalog.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public ServiceType update(@PathVariable String id, @Valid @RequestBody ServiceTypeRequest req) {
        return catalog.update(id, req);
    }
}
