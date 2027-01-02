package com.sunsetbeach.service;

import com.sunsetbeach.entity.MenuCategoryPositionEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.MenuItemMapper;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.MenuItem;
import com.sunsetbeach.model.MenuItemImageFromUrlInput;
import com.sunsetbeach.model.MenuItemInput;
import com.sunsetbeach.repository.MenuCategoryPositionRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.util.NameText;
import com.sunsetbeach.util.NaturalOrder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MenuService {

    private static final List<MenuDepartment> FOOD_FIRST = List.of(MenuDepartment.KITCHEN, MenuDepartment.BAR, MenuDepartment.SPA);

    private final TransactionLock transactionLock;
    private final MenuItemRepository menuItemRepository;
    private final MenuCategoryPositionRepository categoryPositionRepository;
    private final MenuItemMapper menuItemMapper;
    private final AuditLogService auditLogService;

    private final ImageUploadValidator imageUploadValidator;
    private final RemoteImageDownloader remoteImageDownloader;
    private final Path uploadsRoot;

    public MenuService(
            MenuItemRepository menuItemRepository,
            MenuCategoryPositionRepository categoryPositionRepository,
            MenuItemMapper menuItemMapper,
            AuditLogService auditLogService,
            ImageUploadValidator imageUploadValidator,
            RemoteImageDownloader remoteImageDownloader,
            @Value("${app.uploads.root}") String uploadsRoot,
            TransactionLock transactionLock) {
        this.transactionLock = transactionLock;
        this.menuItemRepository = menuItemRepository;
        this.categoryPositionRepository = categoryPositionRepository;
        this.menuItemMapper = menuItemMapper;
        this.auditLogService = auditLogService;
        this.imageUploadValidator = imageUploadValidator;
        this.remoteImageDownloader = remoteImageDownloader;
        this.uploadsRoot = Path.of(uploadsRoot);
    }

    // ---- Photos: one per item, uploads/menu/{itemId}/{random}.{ext}, public under /uploads/** ----

    @Transactional
    public MenuItem setImage(String id, MultipartFile file, String credit, String license, String sourceUrl) {
        MenuItemEntity entity = findOrThrow(id);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file provided");
        }
        String[] meta = cleanCredit(credit, license, sourceUrl);
        return storeImage(entity, imageUploadValidator.validate(file), meta);
    }

    @Transactional
    public MenuItem setImageFromUrl(String id, MenuItemImageFromUrlInput input) {
        MenuItemEntity entity = findOrThrow(id);
        String[] meta = cleanCredit(input.getCredit(), input.getLicense(), input.getSourceUrl());
        // The download runs inside the transaction on purpose: nothing is written until it has succeeded.
        return storeImage(entity, remoteImageDownloader.download(input.getImageUrl()), meta);
    }

    @Transactional
    public MenuItem removeImage(String id) {
        MenuItemEntity entity = findOrThrow(id);
        if (entity.getImagePath() == null) {
            return menuItemMapper.toDto(entity);
        }
        String old = entity.getImagePath();
        entity.setImagePath(null);
        entity.setImageCredit(null);
        entity.setImageLicense(null);
        entity.setImageSourceUrl(null);
        MenuItemEntity saved = menuItemRepository.save(entity);
        deleteFileAfterCommit(saved.getId(), old);
        auditLogService.record(AuditAction.MENU_ITEM_UPDATED, AuditEntityType.MENU_ITEM, saved.getId(),
                "Menu item " + saved.getName() + " photo removed");
        return menuItemMapper.toDto(saved);
    }

    private MenuItem storeImage(MenuItemEntity entity, ImageUploadValidator.ValidatedImage image, String[] meta) {
        Path dir = uploadsRoot.resolve("menu").resolve(entity.getId());
        String filename = imageUploadValidator.randomFilename(image.extension());
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(filename), image.bytes());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write menu photo", e);
        }
        Path written = dir.resolve(filename);
        // A rolled-back save must not leave the new file behind.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        Files.deleteIfExists(written);
                    } catch (IOException ignored) {
                        // best effort
                    }
                }
            }
        });
        String old = entity.getImagePath();
        entity.setImagePath("/uploads/menu/" + entity.getId() + "/" + filename);
        entity.setImageCredit(meta[0]);
        entity.setImageLicense(meta[1]);
        entity.setImageSourceUrl(meta[2]);
        MenuItemEntity saved = menuItemRepository.save(entity);
        if (old != null) {
            deleteFileAfterCommit(saved.getId(), old);
        }
        auditLogService.record(AuditAction.MENU_ITEM_UPDATED, AuditEntityType.MENU_ITEM, saved.getId(),
                "Menu item " + saved.getName() + " photo " + (old == null ? "added" : "replaced"));
        return menuItemMapper.toDto(saved);
    }

    /** Blank = none; length limits and an http(s) link only (the source is rendered as a link on the guest page). */
    private static String[] cleanCredit(String credit, String license, String sourceUrl) {
        String c = blankToNull(credit);
        String l = blankToNull(license);
        String u = blankToNull(sourceUrl);
        if (c != null && c.length() > 200) {
            throw ValidationException.field("credit", "At most 200 characters");
        }
        if (l != null && l.length() > 60) {
            throw ValidationException.field("license", "At most 60 characters");
        }
        if (u != null) {
            if (u.length() > 500) {
                throw ValidationException.field("sourceUrl", "At most 500 characters");
            }
            String lower = u.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
                throw ValidationException.field("sourceUrl", "Must be an http or https link");
            }
        }
        return new String[] {c, l, u};
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Best-effort, after the commit, and only for a path that really is inside this item's own folder. */
    private void deleteFileAfterCommit(String itemId, String imagePath) {
        Runnable delete = () -> {
            String prefix = "/uploads/menu/" + itemId + "/";
            if (!imagePath.startsWith(prefix)) {
                return;
            }
            String filename = imagePath.substring(prefix.length());
            if (filename.contains("/") || filename.contains("\\")) {
                return;
            }
            Path dir = uploadsRoot.resolve("menu").resolve(itemId).normalize();
            Path file = dir.resolve(filename).normalize();
            if (!file.startsWith(dir)) {
                return;
            }
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // best effort
            }
        };
        runAfterCommit(delete);
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    @Transactional(readOnly = true)
    public List<MenuItem> list() {
        return inMenuOrder().map(menuItemMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public MenuItem getById(String id) {
        return menuItemMapper.toDto(findOrThrow(id));
    }

    /**
     * Category by category in the hotel's own order; those nobody gave a place come after, food before drinks and then
     * by name. Dishes by name. Every screen shows the categories as they come.
     */
    private Stream<MenuItemEntity> inMenuOrder() {
        Map<String, Integer> places = categoryPositionRepository.findAll().stream()
                .collect(Collectors.toMap(MenuCategoryPositionEntity::getCategory, MenuCategoryPositionEntity::getPosition));
        List<MenuItemEntity> items = menuItemRepository.findAll();
        Map<String, MenuDepartment> firstDepartment = items.stream()
                .collect(Collectors.toMap(MenuItemEntity::getCategory, MenuItemEntity::getDepartment, BinaryOperator.minBy(Comparator.comparing(FOOD_FIRST::indexOf))));
        return items.stream()
                .sorted(Comparator.comparingInt((MenuItemEntity i) -> places.getOrDefault(i.getCategory(), Integer.MAX_VALUE))
                        .thenComparing(i -> FOOD_FIRST.indexOf(firstDepartment.get(i.getCategory())))
                        .thenComparing(MenuItemEntity::getCategory, NaturalOrder.INSTANCE)
                        .thenComparing(MenuItemEntity::getName, NaturalOrder.INSTANCE));
    }

    @Transactional
    public List<MenuItem> setCategoryOrder(List<String> categories) {
        Set<String> known = menuItemRepository.findAll().stream().map(MenuItemEntity::getCategory).collect(Collectors.toSet());
        for (String category : categories) {
            if (!known.contains(category)) {
                throw ValidationException.field("categories", "No menu item is in the category \"" + category + "\" any more. Reload the page.");
            }
        }
        if (Set.copyOf(categories).size() != categories.size()) {
            throw ValidationException.field("categories", "A category is listed twice.");
        }
        List<String> before = categoryPositionRepository.findAll(Sort.by("position")).stream().map(MenuCategoryPositionEntity::getCategory).toList();
        if (!before.equals(categories)) {
            // The rows are changed in place: they are in the session already, and replacing them behind its back failed on
            // every change after the first.
            Map<String, MenuCategoryPositionEntity> rows = categoryPositionRepository.findAll().stream()
                    .collect(Collectors.toMap(MenuCategoryPositionEntity::getCategory, r -> r));
            List<MenuCategoryPositionEntity> places = new ArrayList<>();
            for (String category : categories) {
                MenuCategoryPositionEntity row = rows.remove(category);
                if (row == null) {
                    row = new MenuCategoryPositionEntity(category, places.size());
                } else {
                    row.setPosition(places.size());
                }
                places.add(row);
            }
            categoryPositionRepository.deleteAll(rows.values());
            categoryPositionRepository.saveAllAndFlush(places);
            auditLogService.record(AuditAction.MENU_CATEGORY_ORDER_CHANGED, AuditEntityType.MENU_ITEM, null,
                    "Menu categories put in order: " + String.join(", ", categories));
        }
        return list();
    }

    @Transactional
    public MenuItem setAvailability(String id, boolean available) {
        MenuItemEntity entity = findOrThrow(id);
        if (entity.isAvailable() != available) {
            entity.setAvailable(available);
            menuItemRepository.save(entity);
            auditLogService.record(AuditAction.MENU_ITEM_UPDATED, AuditEntityType.MENU_ITEM, id,
                    "Menu item " + entity.getName() + (available ? " put back on the menu" : " marked not available"));
        }
        return menuItemMapper.toDto(entity);
    }

    /**
     * The dine-in QR ordering menu ({@code GET /public/menu}) - available, non-SPA items only.
     * Same SPA exclusion {@code OrderPrintingService#printTickets} applies when deciding what
     * gets a kitchen/bar ticket: a treatment is never something a guest picks off a menu screen.
     * Separate from {@link #list()} so the unfiltered staff catalog view is never affected.
     */
    @Transactional(readOnly = true)
    public List<MenuItem> listPublic() {
        return inMenuOrder()
                .filter(MenuService::isPubliclyOrderable)
                .map(menuItemMapper::toDto)
                .toList();
    }

    /**
     * The one definition of "a guest may order this": what {@link #listPublic} shows and what the
     * guest-facing order paths accept ({@code OrderService#requirePubliclyOrderable}). A hidden
     * (unavailable) item or a spa treatment is not on the guest's menu, so it can't be ordered by
     * posting its id either.
     */
    public static boolean isPubliclyOrderable(MenuItemEntity item) {
        return item.isAvailable() && item.getDepartment() != MenuDepartment.SPA;
    }

    /** One name twice in a menu tab, usually at two prices: nobody can tell which one they are pressing. Case and spacing don't tell them apart. */
    private void requireNameFree(MenuItemInput input, String exceptId) {
        transactionLock.hold("menu-item-name");
        menuItemRepository.findAll().stream()
                .filter(i -> !i.getId().equals(exceptId))
                .filter(i -> key(i.getName()).equals(key(input.getName())) && key(i.getCategory()).equals(key(input.getCategory())))
                .findFirst()
                .ifPresent(i -> {
                    throw new ConflictException("\"" + i.getName() + "\" is already in " + i.getCategory()
                            + (i.isAvailable() ? "." : " (not available now). Make it available again or choose another name."));
                });
    }

    private static String key(String text) {
        return NameText.collapse(text).toLowerCase(Locale.ROOT);
    }

    @Transactional
    public MenuItem create(MenuItemInput input) {
        requireNoNearDuplicateCategory(input.getCategory());
        requireNameFree(input, null);
        MenuItemEntity entity = new MenuItemEntity();
        menuItemMapper.applyInput(entity, input);
        MenuItemEntity saved = menuItemRepository.saveAndFlush(entity);
        auditLogService.record(AuditAction.MENU_ITEM_CREATED, AuditEntityType.MENU_ITEM, saved.getId(), "Menu item " + saved.getName() + " created");
        return menuItemMapper.toDto(saved);
    }

    @Transactional
    public MenuItem update(String id, MenuItemInput input) {
        MenuItemEntity entity = findOrThrow(id);
        requireNoNearDuplicateCategory(input.getCategory());
        // Asked only about a changed name or category: items that already share a name (old data) can still be edited.
        if (!key(entity.getName()).equals(key(input.getName())) || !key(entity.getCategory()).equals(key(input.getCategory()))) {
            requireNameFree(input, id);
        }
        String oldName = entity.getName();
        String oldPrice = PriceFormat.baht(entity.getPrice());
        String oldCategory = entity.getCategory();
        MenuDepartment oldDepartment = entity.getDepartment();
        boolean wasAvailable = entity.isAvailable();
        menuItemMapper.applyInput(entity, input);
        MenuItemEntity saved = menuItemRepository.save(entity);

        List<String> changes = new ArrayList<>();
        if (!Objects.equals(oldName, saved.getName())) {
            changes.add("renamed to " + saved.getName());
        }
        AuditChanges.add(changes, "price", oldPrice, PriceFormat.baht(saved.getPrice()));
        AuditChanges.add(changes, "category", oldCategory, saved.getCategory());
        AuditChanges.add(changes, "department", AuditChanges.words(oldDepartment), AuditChanges.words(saved.getDepartment()));
        if (wasAvailable != saved.isAvailable()) {
            changes.add(saved.isAvailable() ? "put back on the menu" : "marked not available");
        }
        auditLogService.record(AuditAction.MENU_ITEM_UPDATED, AuditEntityType.MENU_ITEM, saved.getId(),
                "Menu item " + oldName + " updated" + (changes.isEmpty() ? "" : " (" + String.join("; ", changes) + ")"));

        return menuItemMapper.toDto(saved);
    }

    @Transactional
    public void delete(String id) {
        MenuItemEntity entity = findOrThrow(id);
        try {
            menuItemRepository.deleteById(id);
            menuItemRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This menu item has existing order lines and can't be deleted.");
        }
        auditLogService.record(AuditAction.MENU_ITEM_DELETED, AuditEntityType.MENU_ITEM, id, "Menu item " + entity.getName() + " deleted");
        runAfterCommit(() -> deleteFolder(id));
    }

    /**
     * Category is free text, and the POS builds one tab per distinct spelling - so "cocktails"
     * typed next to an existing "Cocktails" used to become a second tab. A spelling that differs
     * from one already in use only by letter case or spacing is refused, naming the existing one;
     * the exact existing spelling (and any genuinely new name) is accepted. Existing near-duplicate
     * pairs from before this check are left alone - an item keeps its current spelling on edit.
     */
    private void requireNoNearDuplicateCategory(String rawCategory) {
        if (rawCategory == null) {
            return;
        }
        String category = MenuItemMapper.normalizeCategory(rawCategory);
        String key = category.toLowerCase(Locale.ROOT);
        Set<String> existing = menuItemRepository.findAll().stream()
                .map(MenuItemEntity::getCategory)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        if (existing.contains(category)) {
            return;
        }
        existing.stream()
                .filter(c -> MenuItemMapper.normalizeCategory(c).toLowerCase(Locale.ROOT).equals(key))
                .findFirst()
                .ifPresent(match -> {
                    throw ValidationException.field("category", "A category \"" + match + "\" already exists - use that one instead.");
                });
    }

    /** The item's whole photo folder; never fails the delete. */
    private void deleteFolder(String id) {
        try {
            Path dir = uploadsRoot.resolve("menu").resolve(id).normalize();
            if (!dir.startsWith(uploadsRoot.resolve("menu").normalize()) || !Files.isDirectory(dir)) {
                return;
            }
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(f -> {
                    try {
                        Files.deleteIfExists(f);
                    } catch (IOException ignored) {
                        // best effort
                    }
                });
            }
        } catch (IOException | RuntimeException ignored) {
            // best effort
        }
    }

    private MenuItemEntity findOrThrow(String id) {
        return menuItemRepository.findById(id).orElseThrow(() -> new NotFoundException("Menu item not found"));
    }
}
