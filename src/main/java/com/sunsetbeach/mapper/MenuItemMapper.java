package com.sunsetbeach.mapper;

import com.sunsetbeach.util.MoneyText;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.MenuItem;
import com.sunsetbeach.model.MenuItemInput;
import org.springframework.stereotype.Component;

@Component
public class MenuItemMapper {

    public MenuItem toDto(MenuItemEntity entity) {
        MenuItem dto = new MenuItem(
                        entity.getId(),
                        entity.getName(),
                        entity.getDescription(),
                        entity.getCategory(),
                        entity.getDepartment(),
                        PriceFormat.asDecimalString(entity.getPrice()),
                        entity.isAvailable(),
                        TimestampFormat.toUtc(entity.getCreatedAt()))
                .durationMinutes(entity.getDurationMinutes());
        // Absent, not null, when there is no photo (see MenuItem.imagePath).
        if (entity.getImagePath() != null) {
            dto.imagePath(entity.getImagePath());
            if (entity.getImageCredit() != null) {
                dto.imageCredit(entity.getImageCredit());
            }
            if (entity.getImageLicense() != null) {
                dto.imageLicense(entity.getImageLicense());
            }
            if (entity.getImageSourceUrl() != null) {
                dto.imageSourceUrl(entity.getImageSourceUrl());
            }
        }
        return dto;
    }

    /** MenuItemInput is a full replacement on both create and update - applies every field. */
    public void applyInput(MenuItemEntity entity, MenuItemInput input) {
        entity.setName(input.getName().trim());
        // Optional on input (the POS never shows it), but the column stays NOT NULL - "no
        // description" is the empty string, so every reader still gets a string.
        entity.setDescription(input.getDescription() != null ? input.getDescription().trim() : "");
        entity.setCategory(normalizeCategory(input.getCategory()));
        entity.setDepartment(input.getDepartment() != null ? input.getDepartment() : MenuDepartment.KITCHEN);
        entity.setPrice(MoneyText.exactToSatang("price", input.getPrice()));
        entity.setAvailable(input.getIsAvailable() != null ? input.getIsAvailable() : true);
        entity.setDurationMinutes(input.getDurationMinutes().orElse(null));
    }

    /** Trimmed, inner whitespace collapsed - see {@code MenuItemInput.category}. */
    public static String normalizeCategory(String category) {
        return category.trim().replaceAll("\s+", " ");
    }
}
