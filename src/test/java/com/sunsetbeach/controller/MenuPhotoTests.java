package com.sunsetbeach.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.FixedHotelClockConfig;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A menu item's photo: upload, replace (the old file goes), remove, what a non-image does, who may
 * write, and that the guest-facing menu carries the image fields. Not @Transactional: the photo's
 * file removal runs after the commit, which is the thing under test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedHotelClockConfig.class)
class MenuPhotoTests extends AbstractIntegrationTest {

    private static final byte[] PNG = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x02, 0x00, 0x00, 0x00, (byte) 0x90, 0x77, 0x53,
        (byte) 0xDE, 0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54, 0x08, (byte) 0xD7, 0x63, (byte) 0xF8,
        (byte) 0xCF, (byte) 0xC0, 0x00, 0x00, 0x00, 0x03, 0x00, 0x01, 0x18, (byte) 0xDD, (byte) 0x8D,
        (byte) 0xB0, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Value("${app.uploads.root}") private String uploadsRoot;

    private MenuItemEntity item;
    private String managerAuth;
    private String cashierAuth;
    private UserEntity manager;
    private UserEntity cashier;

    @BeforeEach
    void setUp() {
        manager = saveUser(Role.MANAGER);
        cashier = saveUser(Role.CASHIER);
        managerAuth = token(manager);
        cashierAuth = token(cashier);
        item = new MenuItemEntity();
        item.setName("Photo test dish " + UUID.randomUUID());
        item.setDescription("d");
        item.setCategory("Photo tests");
        item.setDepartment(MenuDepartment.KITCHEN);
        item.setPrice(new BigDecimal("100.00"));
        item.setAvailable(true);
        item = menuItemRepository.saveAndFlush(item);
    }

    @AfterEach
    void cleanUp() throws IOException {
        menuItemRepository.deleteById(item.getId());
        deleteTree(folder());
        userRepository.deleteById(manager.getId());
        userRepository.deleteById(cashier.getId());
    }

    @Test
    void upload_replace_remove_keepsTheFolderHonest() throws Exception {
        String first = pathOf(upload(managerAuth, "https://example.org/p", "Jane Doe", "CC BY 2.0")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageCredit").value("Jane Doe"))
                .andExpect(jsonPath("$.imageLicense").value("CC BY 2.0"))
                .andReturn().getResponse().getContentAsString());
        assertThat(first).startsWith("/uploads/menu/" + item.getId() + "/").endsWith(".png");
        assertThat(onDisk(first)).isTrue();

        // Replacing with no credit clears the credit (the hotel's own photo) and removes the old file.
        String second = pathOf(upload(managerAuth, null, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageCredit").doesNotExist())
                .andExpect(jsonPath("$.imageLicense").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        assertThat(second).isNotEqualTo(first);
        assertThat(onDisk(first)).isFalse();
        assertThat(onDisk(second)).isTrue();

        mockMvc.perform(delete("/menu/" + item.getId() + "/image").header("Authorization", managerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imagePath").doesNotExist());
        assertThat(onDisk(second)).isFalse();
        assertThat(menuItemRepository.findById(item.getId()).orElseThrow().getImagePath()).isNull();
    }

    @Test
    void aFileThatIsNotAnImage_isRefused_andNothingIsStored() throws Exception {
        MockMultipartFile svg = new MockMultipartFile("file", "x.png", "image/png",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>1</script></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/menu/" + item.getId() + "/image").file(svg).header("Authorization", managerAuth))
                .andExpect(status().isBadRequest());
        assertThat(menuItemRepository.findById(item.getId()).orElseThrow().getImagePath()).isNull();
        assertThat(Files.exists(folder())).isFalse();
    }

    @Test
    void aSourceLinkThatIsNotHttp_isRefused() throws Exception {
        upload(managerAuth, "javascript:alert(1)", "x", "CC0").andExpect(status().isBadRequest());
    }

    @Test
    void aCashierCannotWritePhotos() throws Exception {
        upload(cashierAuth, null, null, null).andExpect(status().isForbidden());
        mockMvc.perform(delete("/menu/" + item.getId() + "/image").header("Authorization", cashierAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/menu/" + item.getId() + "/image/from-url").header("Authorization", cashierAuth)
                        .contentType("application/json").content("{\"imageUrl\":\"https://images.unsplash.com/a.jpg\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void fromUrl_aHostOffTheList_andPlainHttp_areRefusedInOurOwnWords() throws Exception {
        mockMvc.perform(post("/menu/" + item.getId() + "/image/from-url").header("Authorization", managerAuth)
                        .contentType("application/json").content("{\"imageUrl\":\"https://evil.example.com/a.jpg\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This site is not allowed for photos"));
        mockMvc.perform(post("/menu/" + item.getId() + "/image/from-url").header("Authorization", managerAuth)
                        .contentType("application/json").content("{\"imageUrl\":\"http://images.unsplash.com/a.jpg\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void thePublicMenu_carriesThePhotoFields_andTheFileIsServed() throws Exception {
        String path = pathOf(upload(managerAuth, "https://example.org/p", "Jane", "CC BY 2.0")
                .andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/public/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + item.getId() + "')].imagePath").value(path))
                .andExpect(jsonPath("$[?(@.id=='" + item.getId() + "')].imageLicense").value("CC BY 2.0"))
                .andExpect(jsonPath("$[?(@.id=='" + item.getId() + "')].imageSourceUrl").value("https://example.org/p"));
        mockMvc.perform(get(path)).andExpect(status().isOk());
    }

    @Test
    void deletingTheItem_removesItsFolder() throws Exception {
        upload(managerAuth, null, null, null).andExpect(status().isOk());
        assertThat(Files.exists(folder())).isTrue();
        mockMvc.perform(delete("/menu/" + item.getId()).header("Authorization", managerAuth)).andExpect(status().isOk());
        assertThat(Files.exists(folder())).isFalse();
    }

    private org.springframework.test.web.servlet.ResultActions upload(String auth, String sourceUrl, String credit, String license)
            throws Exception {
        var req = multipart("/menu/" + item.getId() + "/image")
                .file(new MockMultipartFile("file", "dish.png", "image/png", PNG))
                .header("Authorization", auth);
        if (sourceUrl != null) {
            req.param("sourceUrl", sourceUrl);
        }
        if (credit != null) {
            req.param("credit", credit);
        }
        if (license != null) {
            req.param("license", license);
        }
        return mockMvc.perform(req);
    }

    private static String pathOf(String json) {
        int i = json.indexOf("\"imagePath\":\"") + 13;
        return json.substring(i, json.indexOf('"', i));
    }

    private Path folder() {
        return Path.of(uploadsRoot).resolve("menu").resolve(item.getId());
    }

    private boolean onDisk(String publicPath) {
        return Files.exists(folder().resolve(publicPath.substring(publicPath.lastIndexOf('/') + 1)));
    }

    private static void deleteTree(Path dir) throws IOException {
        if (Files.isDirectory(dir)) {
            try (var s = Files.walk(dir)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private UserEntity saveUser(Role role) {
        UserEntity user = new UserEntity();
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local");
        user.setName(user.getEmail());
        user.setPasswordHash("unused");
        user.setRole(role);
        user.setActive(true);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private String token(UserEntity user) {
        return "Bearer " + jwtService.issue(new StaffPrincipal(user.getId(), user.getEmail(), user.getRole()));
    }
}
