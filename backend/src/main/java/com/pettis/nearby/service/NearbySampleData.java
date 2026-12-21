// The small demo directory around Dhaka.
// Feature: Nearby Services.
package com.pettis.nearby.service;

import com.pettis.nearby.model.NearbyCategory;
import java.util.List;

/**
 * Fictional demo directory for the Nearby Services Map (Module 2, Anik), placed around Dhaka. These are NOT real
 * businesses: every name says "(demo data)", addresses are made up ("Demo Road") and phone numbers use the
 * non-existent +000 code. They are shown with a "Sample" badge.
 */
public final class NearbySampleData {
    private NearbySampleData() {}

    public record Entry(String name, NearbyCategory category, String address, double latitude, double longitude,
                        String phone, String openingHours) {}

    public static final List<Entry> ENTRIES = List.of(
            new Entry("Sample Vet Clinic 1 (demo data)", NearbyCategory.VET_CLINIC,
                    "House 1, Demo Road 1, Dhanmondi area, Dhaka (sample address)", 23.7465, 90.3760,
                    "+000-0000-0001", "Daily 09:00-21:00"),
            new Entry("Sample Vet Clinic 2 (demo data)", NearbyCategory.VET_CLINIC,
                    "House 2, Demo Road 2, Gulshan area, Dhaka (sample address)", 23.7925, 90.4078,
                    "+000-0000-0002", "Daily 10:00-20:00"),
            new Entry("Sample Vet Clinic 3 (demo data)", NearbyCategory.VET_CLINIC,
                    "House 3, Demo Road 3, Mirpur area, Dhaka (sample address)", 23.8223, 90.3654,
                    null, "Daily 08:00-18:00"),
            new Entry("Sample Pet Hospital 1 (demo data)", NearbyCategory.PET_HOSPITAL,
                    "Plot 4, Demo Avenue 4, Tejgaon area, Dhaka (sample address)", 23.7639, 90.3925,
                    "+000-0000-0004", "Open 24 hours"),
            new Entry("Sample Pet Hospital 2 (demo data)", NearbyCategory.PET_HOSPITAL,
                    "Plot 5, Demo Avenue 5, Uttara area, Dhaka (sample address)", 23.8759, 90.3795,
                    "+000-0000-0005", "Open 24 hours"),
            new Entry("Sample Pet Store 1 (demo data)", NearbyCategory.PET_STORE,
                    "Shop 6, Demo Market 6, Banani area, Dhaka (sample address)", 23.7937, 90.4066,
                    null, "Daily 10:00-22:00"),
            new Entry("Sample Pet Store 2 (demo data)", NearbyCategory.PET_STORE,
                    "Shop 7, Demo Market 7, Mohammadpur area, Dhaka (sample address)", 23.7662, 90.3589,
                    "+000-0000-0007", "Daily 11:00-21:00"),
            new Entry("Sample Pet Store 3 (demo data)", NearbyCategory.PET_STORE,
                    "Shop 8, Demo Market 8, Bashundhara area, Dhaka (sample address)", 23.8193, 90.4526,
                    null, null),
            new Entry("Sample Grooming Studio 1 (demo data)", NearbyCategory.GROOMING,
                    "Level 2, Demo Tower 9, Farmgate area, Dhaka (sample address)", 23.7577, 90.3897,
                    "+000-0000-0009", "Daily 11:00-19:00"),
            new Entry("Sample Grooming Studio 2 (demo data)", NearbyCategory.GROOMING,
                    "Level 1, Demo Tower 10, Badda area, Dhaka (sample address)", 23.7806, 90.4263,
                    null, "Daily 12:00-20:00"),
            new Entry("Sample Training and Boarding 1 (demo data)", NearbyCategory.TRAINING_BOARDING,
                    "Demo Lane 11, Motijheel area, Dhaka (sample address)", 23.7330, 90.4172,
                    "+000-0000-0011", "Daily 07:00-19:00"),
            new Entry("Sample Pet Services 1 (demo data)", NearbyCategory.OTHER,
                    "Demo Lane 12, Wari area, Dhaka (sample address)", 23.7183, 90.4205,
                    null, "Daily 09:00-17:00"));
}
