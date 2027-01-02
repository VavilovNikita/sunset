package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.MenuItem;
import com.sunsetbeach.model.MenuItemInput;
import com.sunsetbeach.model.Table;
import com.sunsetbeach.model.TableInput;
import com.sunsetbeach.model.TableShape;
import com.sunsetbeach.model.Zone;
import java.math.BigDecimal;
import java.util.UUID;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.repository.MenuItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Menu categories are free text and the POS draws one tab per distinct spelling, so a category
 * differing from an existing one only by case or spacing must be refused rather than become a
 * second tab. Also: a menu item needs no description, and a table keeps the shape it was given.
 */
@SpringBootTest
@Transactional
class MenuCategoryAndTableShapeTests extends AbstractIntegrationTest {

    @Autowired private MenuService menuService;
    @Autowired private TableService tableService;
    @Autowired private MenuItemRepository menuItemRepository;

    private static MenuItemInput item(String category) {
        return new MenuItemInput("Item " + UUID.randomUUID().toString().substring(0, 8), category, new BigDecimal("100.00"));
    }

    @Test
    void aCategoryDifferingOnlyByCaseOrSpacing_isRefused_namingTheExistingOne() {
        String existing = "Cocktails " + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        menuService.create(item(existing));

        assertThatThrownBy(() -> menuService.create(item(existing.toLowerCase())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining(existing);
        assertThatThrownBy(() -> menuService.create(item("  " + existing.toLowerCase().replace(" ", "   ") + " ")))
                .isInstanceOf(ValidationException.class);
        // Spacing alone normalizes onto the existing spelling - the same tab, not a new one.
        assertThat(menuService.create(item("  " + existing.replace(" ", "   ") + " ")).getCategory()).isEqualTo(existing);
    }

    @Test
    void theExactExistingSpelling_andANewName_areAccepted() {
        String existing = "Mocktails " + UUID.randomUUID().toString().substring(0, 6);
        menuService.create(item(existing));

        assertThat(menuService.create(item(existing)).getCategory()).isEqualTo(existing);
        assertThat(menuService.create(item(" Brand  new " + existing + " ")).getCategory()).isEqualTo("Brand new " + existing);
    }

    @Test
    void anItemWithoutADescription_isSavedWithAnEmptyOne() {
        MenuItem created = menuService.create(item("Sides " + UUID.randomUUID()));

        assertThat(created.getDescription()).isEmpty();
    }

    @Test
    void aTableKeepsItsShape_andDefaultsToRound() {
        Table round = tableService.create(new TableInput(Zone.RESTAURANT, "Shape test A", 4));
        Table rectangle = tableService.create(new TableInput(Zone.RESTAURANT, "Shape test B", 8).shape(TableShape.RECTANGLE));

        assertThat(round.getShape()).isEqualTo(TableShape.ROUND);
        assertThat(rectangle.getShape()).isEqualTo(TableShape.RECTANGLE);
        assertThat(rectangle.getCapacity()).isEqualTo(8);
    }

    @Test
    void oneNameTwiceInACategory_isRefused_onCreateAndOnRename_butAnOldPairCanStillBeEdited() {
        String category = "Mains " + UUID.randomUUID().toString().substring(0, 6);
        menuService.create(new MenuItemInput("Pad Thai", category, new BigDecimal("180.00")));
        MenuItem other = menuService.create(new MenuItemInput("Green curry", category, new BigDecimal("190.00")));

        assertThatThrownBy(() -> menuService.create(new MenuItemInput(" pad   thai ", category, new BigDecimal("200.00"))))
                .isInstanceOf(ConflictException.class)
                .hasMessage("\"Pad Thai\" is already in " + category + ".");
        assertThatThrownBy(() -> menuService.update(other.getId(), new MenuItemInput("PAD THAI", category, new BigDecimal("190.00"))))
                .isInstanceOf(ConflictException.class);
        menuService.create(new MenuItemInput("Pad Thai", category + " for kids", new BigDecimal("90.00"))); // another tab is another dish

        MenuItemEntity old = new MenuItemEntity();
        old.setName("Pad Thai");
        old.setDescription("");
        old.setCategory(category);
        old.setDepartment(com.sunsetbeach.model.MenuDepartment.KITCHEN);
        old.setPrice(new BigDecimal("170.00"));
        String oldId = menuItemRepository.saveAndFlush(old).getId();
        assertThat(menuService.update(oldId, new MenuItemInput("Pad Thai", category, new BigDecimal("175.00"))).getId()).isEqualTo(oldId);
    }

    @Test
    void aPriceTheColumnCannotHold_isRefusedOnThePrice() {
        assertThatThrownBy(() -> menuService.create(new MenuItemInput("Gold steak", "Mains " + UUID.randomUUID(), new BigDecimal("1e12"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("At most");
    }

    @Test
    void oneTableNameTwiceInAZone_isRefused_onCreateAndOnRenameOrMove() {
        String label = "D" + UUID.randomUUID().toString().substring(0, 6);
        Table first = tableService.create(new TableInput(Zone.RESTAURANT, label, 4));
        Table bar = tableService.create(new TableInput(Zone.BAR, label, 2)); // another zone is another table

        assertThatThrownBy(() -> tableService.create(new TableInput(Zone.RESTAURANT, " " + label.toUpperCase() + " ", 2)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining(label);
        assertThatThrownBy(() -> tableService.update(bar.getId(), new TableInput(Zone.RESTAURANT, label, 2))).isInstanceOf(ConflictException.class);
        assertThat(tableService.update(first.getId(), new TableInput(Zone.RESTAURANT, label, 6)).getCapacity()).isEqualTo(6);
        tableService.update(first.getId(), new TableInput(Zone.RESTAURANT, label, 6).isActive(false));
        assertThatThrownBy(() -> tableService.create(new TableInput(Zone.RESTAURANT, label, 2)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("switched off");
    }

    @Test
    void theCategoryOrder_canBeChangedAgain_andACategoryCanLeaveIt() {
        String a = "Order A " + UUID.randomUUID();
        String b = "Order B " + UUID.randomUUID();
        menuService.create(item(a));
        menuService.create(item(b));

        menuService.setCategoryOrder(java.util.List.of(a, b));
        menuService.setCategoryOrder(java.util.List.of(b, a));
        assertThat(menuService.list()).extracting(com.sunsetbeach.model.MenuItem::getCategory).startsWith(b, a);
        menuService.setCategoryOrder(java.util.List.of(a));
        assertThat(menuService.list()).extracting(com.sunsetbeach.model.MenuItem::getCategory).startsWith(a);
    }
}
