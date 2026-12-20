package com.lsms.inventory;

import com.lsms.auth.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Consumables. Staff record restocks and usage; only the manager adds items or changes thresholds. */
@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
public class InventoryController {
    private final InventoryService inventory;

    public InventoryController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping
    public List<InventoryItem> list() {
        return inventory.list();
    }

    @GetMapping("/transactions")
    public List<InventoryDtos.Transaction> transactions(@RequestParam(defaultValue = "20") int limit) {
        return inventory.recentTransactions(Math.min(Math.max(limit, 1), 100));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public InventoryItem create(@Valid @RequestBody InventoryDtos.ItemRequest req) {
        return inventory.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public InventoryItem update(@PathVariable String id, @Valid @RequestBody InventoryDtos.ItemRequest req) {
        return inventory.updateSettings(id, req);
    }

    @PostMapping("/{id}/adjust")
    public InventoryItem adjust(@PathVariable String id, @Valid @RequestBody InventoryDtos.AdjustRequest req) {
        return inventory.adjust(id, req, CurrentUser.get());
    }
}
