package com.sunsetbeach.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Where a menu category stands in the menu. Categories are free text on {@link MenuItemEntity}; one without a row comes last, by name. */
@Entity
@Table(name = "MenuCategoryPosition")
public class MenuCategoryPositionEntity {

    @Id
    @Column(name = "category", nullable = false)
    private String category;

    @Column(name = "position", nullable = false)
    private int position;

    protected MenuCategoryPositionEntity() {
    }

    public MenuCategoryPositionEntity(String category, int position) {
        this.category = category;
        this.position = position;
    }

    public String getCategory() {
        return category;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
