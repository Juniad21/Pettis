// Adds the starter products on first start.
// Feature: Marketplace.
package com.pettis.marketplace.service;

import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ProductCategory;
import com.pettis.marketplace.model.ProductPetType;
import com.pettis.marketplace.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Marketplace starter catalog (Module 3, Anik). Runs on startup only when the products table is empty and
 * app.catalog.seed is true (the default; set APP_CATALOG_SEED=false or app.catalog.seed=false to turn it off), so
 * it is idempotent. Every product is fictional and generic: no brand names, original short descriptions and no
 * images (the UI shows a category icon). Prices are in BDT. A failure is logged and never stops the app.
 */
@Component
public class ProductCatalogSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductCatalogSeeder.class);

    record Seed(String name, ProductCategory category, ProductPetType petType, String packSizeLabel, int packUnits,
                String price, int stock, String description) {}

    private static final ProductCategory FOOD = ProductCategory.FOOD;
    private static final ProductCategory TREATS = ProductCategory.TREATS;
    private static final ProductCategory TOYS = ProductCategory.TOYS;
    private static final ProductCategory ACCESSORIES = ProductCategory.ACCESSORIES;
    private static final ProductCategory GROOMING = ProductCategory.GROOMING;
    private static final ProductCategory HEALTH = ProductCategory.HEALTH_CARE;
    private static final ProductCategory LITTER = ProductCategory.LITTER;
    private static final ProductCategory BEDDING = ProductCategory.BEDDING;
    private static final ProductPetType DOG = ProductPetType.DOG;
    private static final ProductPetType CAT = ProductPetType.CAT;
    private static final ProductPetType BIRD = ProductPetType.BIRD;
    private static final ProductPetType RABBIT = ProductPetType.RABBIT;
    private static final ProductPetType FISH = ProductPetType.FISH;
    private static final ProductPetType ALL = ProductPetType.ALL;

    static final List<Seed> CATALOG = List.of(
            // Food: packUnits = daily servings in one pack
            new Seed("Adult Dog Dry Food", FOOD, DOG, "3 kg", 30, "2450.00", 40,
                    "Complete daily kibble for grown dogs, with chicken and rice for steady energy."),
            new Seed("Puppy Dry Food", FOOD, DOG, "1.5 kg", 20, "1350.00", 35,
                    "Small, soft kibble sized for young mouths, with extra protein for growing puppies."),
            new Seed("Senior Dog Dry Food", FOOD, DOG, "3 kg", 30, "2650.00", 20,
                    "Lighter recipe for older dogs, gentle on joints and digestion."),
            new Seed("Dog Wet Food Trays", FOOD, DOG, "pack of 8", 8, "880.00", 30,
                    "Meaty chunks in gravy, one tray per meal. Mix with dry food or serve alone."),
            new Seed("Adult Cat Dry Food", FOOD, CAT, "1.2 kg", 24, "1150.00", 45,
                    "Crunchy fish-flavoured kibble for indoor and outdoor adult cats."),
            new Seed("Kitten Wet Food Pouches", FOOD, CAT, "pack of 12", 12, "960.00", 60,
                    "Tender pouches in jelly for kittens up to one year old."),
            new Seed("Adult Cat Wet Food Cans", FOOD, CAT, "pack of 6", 6, "720.00", 50,
                    "Smooth pate with tuna. Keeps cats hydrated alongside dry food."),
            new Seed("Budgie Seed Mix", FOOD, BIRD, "1 kg", 60, "450.00", 30,
                    "Clean millet and canary seed blend for budgies and other small parrots."),
            new Seed("Rabbit Pellets with Timothy Hay", FOOD, RABBIT, "2 kg", 40, "890.00", 25,
                    "High-fibre pellets that support healthy teeth and digestion."),
            new Seed("Tropical Fish Flakes", FOOD, FISH, "100 g", 90, "380.00", 40,
                    "Thin flakes that float, for guppies, tetras and other community fish."),
            // Treats
            new Seed("Chicken Jerky Dog Treats", TREATS, DOG, "200 g", 20, "520.00", 50,
                    "Slow-dried chicken strips for training and rewards."),
            new Seed("Dental Chew Sticks", TREATS, DOG, "pack of 14", 14, "640.00", 40,
                    "One chew a day helps keep teeth cleaner and breath fresher."),
            new Seed("Creamy Cat Treat Tubes", TREATS, CAT, "pack of 10", 10, "450.00", 55,
                    "Lickable treat to serve from the tube or over food."),
            new Seed("Crunchy Salmon Cat Bites", TREATS, CAT, "80 g", 16, "290.00", 0,
                    "Crisp outside, soft centre. A small handful is a perfect reward."),
            new Seed("Millet Spray for Birds", TREATS, BIRD, "pack of 6", 6, "260.00", 20,
                    "Natural millet sprays to hang in the cage as a foraging treat."),
            new Seed("Apple Wood Chew Sticks", TREATS, RABBIT, "pack of 10", 10, "320.00", 18,
                    "Untreated wood sticks that rabbits and guinea pigs love to gnaw."),
            // Toys
            new Seed("Rope Chew Toy", TOYS, DOG, "1 piece", 1, "350.00", 30,
                    "Knotted cotton rope for tug games and chewing."),
            new Seed("Squeaky Rubber Ball", TOYS, DOG, "pack of 2", 2, "280.00", 45,
                    "Bouncy balls with a squeaker, sized for medium dogs."),
            new Seed("Feather Wand Cat Teaser", TOYS, CAT, "1 piece", 1, "320.00", 35,
                    "Flexible wand with feathers to get indoor cats jumping."),
            new Seed("Catnip Mice", TOYS, CAT, "pack of 3", 3, "240.00", 40,
                    "Soft little mice filled with dried catnip."),
            new Seed("Hanging Bird Swing with Bells", TOYS, BIRD, "1 piece", 1, "390.00", 15,
                    "Wooden swing with a bell for budgies and lovebirds."),
            new Seed("Hay Ball Toy for Small Pets", TOYS, RABBIT, "1 piece", 1, "260.00", 12,
                    "Woven ball to stuff with hay; part toy, part snack."),
            // Accessories
            new Seed("Adjustable Nylon Dog Collar", ACCESSORIES, DOG, "1 piece", 1, "450.00", 25,
                    "Sturdy collar with a quick-release buckle and a ring for an ID tag."),
            new Seed("Reflective Dog Leash, 1.5 m", ACCESSORIES, DOG, "1 piece", 1, "690.00", 20,
                    "Padded handle and reflective stitching for evening walks."),
            new Seed("Cat Breakaway Collar with Bell", ACCESSORIES, CAT, "1 piece", 1, "260.00", 30,
                    "Opens if it catches on something, so your cat stays safe."),
            new Seed("Stainless Steel Pet Bowl", ACCESSORIES, ALL, "1 piece", 1, "380.00", 50,
                    "Easy-clean bowl with a rubber base that does not slide."),
            new Seed("Pet Travel Carrier, Small", ACCESSORIES, ALL, "1 piece", 1, "2450.00", 8,
                    "Ventilated carrier for cats and small dogs, for vet trips and travel."),
            new Seed("Aquarium Air Pump", ACCESSORIES, FISH, "1 piece", 1, "950.00", 10,
                    "Quiet pump for tanks up to 60 litres, with tubing and an air stone."),
            // Grooming
            new Seed("Gentle Oatmeal Pet Shampoo", GROOMING, ALL, "250 ml", 10, "520.00", 30,
                    "Mild shampoo for sensitive skin. About ten baths per bottle."),
            new Seed("Slicker Brush", GROOMING, ALL, "1 piece", 1, "420.00", 25,
                    "Fine pins lift loose fur and small tangles."),
            new Seed("Pet Nail Clipper", GROOMING, ALL, "1 piece", 1, "390.00", 20,
                    "Sharp, safe clipper with a guard to avoid cutting too short."),
            new Seed("Ear Cleaning Solution", GROOMING, DOG, "120 ml", 20, "450.00", 20,
                    "Gentle rinse that loosens wax. Use once or twice a week."),
            // Health care
            new Seed("Dog Multivitamin Chews", HEALTH, DOG, "pack of 60", 60, "1250.00", 20,
                    "One soft chew a day for coat, joints and general wellbeing."),
            new Seed("Hairball Control Paste", HEALTH, CAT, "70 g", 35, "690.00", 18,
                    "Malt paste that helps hair pass naturally. A small amount daily."),
            new Seed("Pet Probiotic Powder", HEALTH, ALL, "pack of 30 sachets", 30, "980.00", 15,
                    "One sachet a day over food to support digestion."),
            new Seed("Aquarium Water Conditioner", HEALTH, FISH, "250 ml", 50, "420.00", 20,
                    "Makes tap water safe for fish at every water change."),
            // Litter
            new Seed("Cat Litter, Clumping", LITTER, CAT, "10 L", 30, "1150.00", 40,
                    "Forms firm clumps for easy scooping and controls odour."),
            new Seed("Cat Litter, Silica Crystal", LITTER, CAT, "5 L", 30, "1350.00", 25,
                    "Light crystals that absorb moisture and last for weeks."),
            new Seed("Paper Bedding Litter for Small Pets", LITTER, RABBIT, "10 L", 21, "780.00", 15,
                    "Soft, dust-low recycled paper for rabbit and guinea pig cages."),
            // Bedding
            new Seed("Orthopedic Dog Bed, Medium", BEDDING, DOG, "1 piece", 1, "3950.00", 6,
                    "Foam base that supports joints, with a washable cover."),
            new Seed("Cozy Cat Cave Bed", BEDDING, CAT, "1 piece", 1, "1850.00", 10,
                    "Covered felt bed for cats that like to hide while they nap."),
            new Seed("Soft Fleece Pet Blanket", BEDDING, ALL, "1 piece", 1, "650.00", 30,
                    "Warm, machine-washable blanket for beds, crates and sofas."));

    private final ProductRepository products;
    private final TransactionTemplate tx;
    private final boolean enabled;

    public ProductCatalogSeeder(ProductRepository products, PlatformTransactionManager txManager,
                                @Value("${app.catalog.seed:true}") boolean enabled) {
        this.products = products;
        this.tx = new TransactionTemplate(txManager);
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        try {
            Integer inserted = tx.execute(status -> {
                if (products.count() > 0) {
                    return 0;
                }
                List<Product> rows = new ArrayList<>();
                Set<String> slugs = new HashSet<>();
                for (Seed s : CATALOG) {
                    Product p = new Product();
                    p.setName(s.name());
                    p.setSlug(uniqueSlug(s.name(), slugs));
                    p.setCategory(s.category());
                    p.setPetType(s.petType());
                    p.setBrand(null);
                    p.setDescription(s.description());
                    p.setPrice(new BigDecimal(s.price()).setScale(2));
                    p.setPackSizeLabel(s.packSizeLabel());
                    p.setPackUnits(s.packUnits());
                    p.setStock(s.stock());
                    p.setImageUrl(null);
                    p.setActive(true);
                    rows.add(p);
                }
                products.saveAll(rows);
                return rows.size();
            });
            if (inserted != null && inserted > 0) {
                log.info("Marketplace catalog seeded with {} products", inserted);
            }
        } catch (Exception e) {
            log.warn("Marketplace catalog seeding failed: {}", e.getMessage());
        }
    }

    static String slugify(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return s.isEmpty() ? "product" : s;
    }

    private static String uniqueSlug(String name, Set<String> taken) {
        String base = slugify(name);
        String slug = base;
        for (int i = 2; !taken.add(slug); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }
}
