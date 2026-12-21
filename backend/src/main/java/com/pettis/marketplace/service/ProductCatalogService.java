// Searches and recommends products.
// Feature: Marketplace.
package com.pettis.marketplace.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ProductCategory;
import com.pettis.marketplace.model.ProductPetType;
import com.pettis.marketplace.repository.ProductRepository;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marketplace browsing (Module 3, Anik): search, filters, product details, category counts and recommendations
 * for one of the caller's pets. Inactive products are never shown (a 404 for their details).
 */
@Service
public class ProductCatalogService {

    public static final String NOT_FOUND = "Product not found";
    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 48;
    public static final int MAX_RELATED = 6;
    public static final int MAX_RECOMMENDED = 12;
    public static final int MAX_QUERY = 80;

    private final ProductRepository products;
    private final PetRepository pets;

    public ProductCatalogService(ProductRepository products, PetRepository pets) {
        this.products = products;
        this.pets = pets;
    }

    @Transactional(readOnly = true)
    public ProductPage browse(String q, String category, String petType, BigDecimal minPrice, BigDecimal maxPrice,
                              Boolean inStock, String sort, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        String query = q == null ? "" : q.trim();
        if (query.length() > MAX_QUERY) {
            problems.put("q", "Search must be at most " + MAX_QUERY + " characters");
        }
        ProductCategory cat = parseEnum(ProductCategory.class, category, "category", "Unknown category", problems);
        ProductPetType pt = parseEnum(ProductPetType.class, petType, "petType", "Unknown pet type", problems);
        if (minPrice != null && minPrice.signum() < 0) {
            problems.put("minPrice", "Minimum price cannot be negative");
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            problems.put("maxPrice", "Maximum price cannot be negative");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            problems.put("maxPrice", "Maximum price must be at least the minimum price");
        }
        Sort order = sortOf(sort, problems);
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }

        Specification<Product> spec = (root, cq, cb) -> cb.isTrue(root.get("active"));
        if (!query.isEmpty()) {
            String lower = query.toLowerCase(Locale.ROOT);
            String like = "%" + escapeLike(lower) + "%";
            List<ProductCategory> cats = Arrays.stream(ProductCategory.values())
                    .filter(c -> c.label().toLowerCase(Locale.ROOT).contains(lower)
                            || c.name().toLowerCase(Locale.ROOT).replace('_', ' ').contains(lower))
                    .toList();
            spec = spec.and((root, cq, cb) -> {
                var byName = cb.like(cb.lower(root.get("name")), like, '\\');
                return cats.isEmpty() ? byName : cb.or(byName, root.get("category").in(cats));
            });
        }
        if (cat != null) {
            spec = spec.and((root, cq, cb) -> cb.equal(root.get("category"), cat));
        }
        if (pt != null) {
            // A dog filter also shows products for every pet; the ALL filter shows only those.
            spec = spec.and((root, cq, cb) -> pt == ProductPetType.ALL
                    ? cb.equal(root.get("petType"), ProductPetType.ALL)
                    : root.get("petType").in(List.of(pt, ProductPetType.ALL)));
        }
        if (minPrice != null) {
            spec = spec.and((root, cq, cb) -> cb.greaterThanOrEqualTo(root.get("price"), minPrice));
        }
        if (maxPrice != null) {
            spec = spec.and((root, cq, cb) -> cb.lessThanOrEqualTo(root.get("price"), maxPrice));
        }
        if (Boolean.TRUE.equals(inStock)) {
            spec = spec.and((root, cq, cb) -> cb.greaterThan(root.get("stock"), 0));
        }
        Page<Product> found = products.findAll(spec, PageRequest.of(p, n, order));
        return new ProductPage(found.getContent().stream().map(ProductCatalogService::toCard).toList(), p, n,
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProductDetail detail(Long id) {
        Product p = products.findByIdAndActiveTrue(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        List<ProductCard> related = products.findByCategoryAndActiveTrueAndIdNot(p.getCategory(), p.getId(),
                        PageRequest.of(0, MAX_RELATED, Sort.by(Sort.Order.desc("ratingCount"), Sort.Order.asc("name"))))
                .stream().map(ProductCatalogService::toCard).toList();
        return new ProductDetail(p.getId(), p.getName(), p.getSlug(), p.getCategory().name(), p.getPetType().name(),
                p.getBrand(), p.getDescription(), p.getPackSizeLabel(), p.getPackUnits(), p.getPrice(), p.getStock(),
                p.getStock() > 0, UploadUrls.current(p.getImageUrl()), p.getAverageRating(), p.getRatingCount(), p.getCreatedAt(),
                related);
    }

    /** Every category in a fixed order, with its number of active products (0 included). */
    @Transactional(readOnly = true)
    public List<CategoryCount> categories() {
        Map<ProductCategory, Long> counts = new EnumMap<>(ProductCategory.class);
        for (Object[] row : products.countActiveByCategory()) {
            counts.put((ProductCategory) row[0], ((Number) row[1]).longValue());
        }
        return Arrays.stream(ProductCategory.values())
                .map(c -> new CategoryCount(c.name(), c.label(), counts.getOrDefault(c, 0L)))
                .toList();
    }

    /** Products for the pet's species first, then products for every pet; 404 if the pet is not the caller's. */
    @Transactional(readOnly = true)
    public RecommendedView recommended(User user, Long petId) {
        Pet pet = pets.findByIdAndOwner(petId, user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        ProductPetType type = petTypeForSpecies(pet.getSpecies());
        Sort order = Sort.by(Sort.Order.desc("ratingCount"), Sort.Order.desc("stock"), Sort.Order.asc("name"));
        List<Product> picked = new ArrayList<>();
        if (type != null) {
            picked.addAll(products.findByPetTypeAndActiveTrue(type, PageRequest.of(0, MAX_RECOMMENDED, order)));
        }
        if (picked.size() < MAX_RECOMMENDED) {
            picked.addAll(products.findByPetTypeAndActiveTrue(ProductPetType.ALL,
                    PageRequest.of(0, MAX_RECOMMENDED - picked.size(), order)));
        }
        return new RecommendedView(pet.getId(), pet.getName(), type == null ? ProductPetType.ALL.name() : type.name(),
                picked.stream().map(ProductCatalogService::toCard).toList());
    }

    // ---------- helpers ----------

    public static ProductCard toCard(Product p) {
        return new ProductCard(p.getId(), p.getName(), p.getSlug(), p.getCategory().name(), p.getPetType().name(),
                p.getBrand(), p.getPackSizeLabel(), p.getPackUnits(), p.getPrice(), p.getStock(), p.getStock() > 0,
                UploadUrls.current(p.getImageUrl()), p.getAverageRating(), p.getRatingCount());
    }

    /** Best-effort mapping of the free-text species on a Pet ("Dog", "kitten"...); null when unknown. */
    public static ProductPetType petTypeForSpecies(String species) {
        String s = species == null ? "" : species.toLowerCase(Locale.ROOT);
        if (s.contains("dog") || s.contains("puppy")) {
            return ProductPetType.DOG;
        }
        if (s.contains("cat") || s.contains("kitten")) {
            return ProductPetType.CAT;
        }
        if (s.contains("bird") || s.contains("parrot") || s.contains("budgie") || s.contains("parakeet")
                || s.contains("cockatiel") || s.contains("lovebird") || s.contains("pigeon")) {
            return ProductPetType.BIRD;
        }
        if (s.contains("rabbit") || s.contains("bunny")) {
            return ProductPetType.RABBIT;
        }
        if (s.contains("fish") || s.contains("betta") || s.contains("guppy")) {
            return ProductPetType.FISH;
        }
        return null;
    }

    private static Sort sortOf(String sort, Map<String, String> problems) {
        String s = sort == null || sort.isBlank() ? "newest" : sort.trim();
        return switch (s) {
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case "priceAsc" -> Sort.by(Sort.Order.asc("price"), Sort.Order.asc("id"));
            case "priceDesc" -> Sort.by(Sort.Order.desc("price"), Sort.Order.asc("id"));
            case "name" -> Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
            default -> {
                problems.put("sort", "Sort must be newest, priceAsc, priceDesc or name");
                yield Sort.unsorted();
            }
        };
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String field, String message,
                                                   Map<String, String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            problems.put(field, message);
            return null;
        }
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
