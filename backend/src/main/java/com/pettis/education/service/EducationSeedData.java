// The built-in guides in English and Bangla.
// Feature: Education Hub.
package com.pettis.education.service;

import com.pettis.education.model.ResourceCategory;
import java.util.List;

/**
 * Built-in Education Hub guides (Stage 4): English originals with hand-written Bangla translations.
 *
 * REVIEW BEFORE PUBLISHING: this is general, educational pet-care information, not veterinary advice.
 * Have a veterinarian and a native Bangla speaker review the text before a public launch.
 * Rules for editing: no medicine names with doses, and every first-aid guide must tell the owner
 * to contact a vet immediately in an emergency.
 *
 * Content format (rendered by the frontend's RichText): blank line between blocks, "- " bullets, **bold**.
 */
public final class EducationSeedData {
    private EducationSeedData() {}

    public record Guide(String title, String summary, String content, ResourceCategory category, String species,
                 String videoQuery, String bnTitle, String bnSummary, String bnContent) {}

    public static final List<Guide> GUIDES = List.of(

            // ---------- 1. Dog feeding ----------
            new Guide(
                    "Feeding your adult dog",
                    "How often, what and how much to feed an adult dog, and which foods to never share.",
                    """
                    **How often**
                    - Most adult dogs do well on two meals a day at regular times.
                    - Puppies need smaller, more frequent meals. Ask your vet for a schedule.

                    **What to feed**
                    - Choose a complete and balanced dog food that suits your dog's age, size and activity level.
                    - Use the feeding guide on the package as a starting point, then adjust with your vet based on your dog's body shape.
                    - Treats should be only a small part of the daily food (about one tenth).

                    **Water**
                    - Keep clean, fresh water available at all times and wash the bowl every day.

                    **Changing food**
                    - Switch to a new food slowly over about a week, mixing in a little more of the new food each day, to avoid an upset stomach.

                    **Watch out**
                    - Never give cooked bones, chocolate, grapes, raisins, onions, garlic or anything with xylitol (a sweetener).
                    - Talk to your vet if your dog suddenly eats much more or much less, or gains or loses weight.""",
                    ResourceCategory.FEEDING, "Dog", "how much to feed an adult dog",
                    "প্রাপ্তবয়স্ক কুকুরকে খাওয়ানোর নিয়ম",
                    "প্রাপ্তবয়স্ক কুকুরকে কতবার, কী এবং কতটুকু খাওয়াবেন, আর কোন খাবার কখনোই দেবেন না।",
                    """
                    **কতবার খাওয়াবেন**
                    - বেশিরভাগ প্রাপ্তবয়স্ক কুকুর প্রতিদিন নির্দিষ্ট সময়ে দুইবার খাবার পেলে ভালো থাকে।
                    - কুকুরছানাদের অল্প অল্প করে বেশি বার খাওয়াতে হয়। সময়সূচির জন্য পশুচিকিৎসকের পরামর্শ নিন।

                    **কী খাওয়াবেন**
                    - কুকুরের বয়স, আকার ও চলাফেরার মাত্রা অনুযায়ী একটি সম্পূর্ণ ও সুষম কুকুরের খাবার বেছে নিন।
                    - প্যাকেটে দেওয়া খাওয়ানোর নির্দেশনা দিয়ে শুরু করুন, তারপর কুকুরের শরীরের গঠন দেখে পশুচিকিৎসকের সাথে পরিমাণ ঠিক করুন।
                    - ট্রিট বা পুরস্কারের খাবার দৈনিক খাবারের সামান্য অংশ (প্রায় দশ ভাগের এক ভাগ) হওয়া উচিত।

                    **পানি**
                    - সবসময় পরিষ্কার, তাজা পানি রাখুন এবং প্রতিদিন বাটি ধুয়ে দিন।

                    **খাবার বদলানো**
                    - পেট খারাপ এড়াতে প্রায় এক সপ্তাহ ধরে প্রতিদিন একটু একটু করে নতুন খাবার মিশিয়ে ধীরে ধীরে খাবার বদলান।

                    **সাবধান**
                    - রান্না করা হাড়, চকলেট, আঙুর, কিশমিশ, পেঁয়াজ, রসুন বা জাইলিটল (এক ধরনের মিষ্টিকারক) আছে এমন কিছু কখনোই দেবেন না।
                    - কুকুর হঠাৎ অনেক বেশি বা অনেক কম খেলে, অথবা ওজন বাড়লে বা কমলে পশুচিকিৎসকের সাথে কথা বলুন।"""),

            // ---------- 2. Cat feeding ----------
            new Guide(
                    "Feeding your cat and keeping them hydrated",
                    "Cats need a meat-based complete diet and often drink too little. Simple ways to feed them well.",
                    """
                    **Cats need meat**
                    - Cats are obligate carnivores. Feed a complete and balanced cat food. Dog food or a vegetarian diet does not meet their needs.

                    **Meals**
                    - Many cats prefer several small meals spread through the day.
                    - Follow the package guide as a starting point and ask your vet if your cat is gaining or losing weight.

                    **Water**
                    - Many cats drink very little. Wet food adds water to the diet.
                    - Put water bowls away from the food and the litter box. Some cats prefer wide, shallow bowls or running water.
                    - Milk is not needed. Many adult cats cannot digest it well and get diarrhoea. Water is the best drink.

                    **Changing food**
                    - Change food slowly over about a week by mixing old and new food.

                    **When to call the vet**
                    - A cat that stops eating for more than a day can become seriously ill. Contact your vet promptly.""",
                    ResourceCategory.FEEDING, "Cat", "how to feed a cat healthy diet and water",
                    "বিড়ালকে খাওয়ানো এবং পর্যাপ্ত পানি খাওয়ানো",
                    "বিড়ালের মাংসভিত্তিক সম্পূর্ণ খাবার দরকার এবং তারা প্রায়ই খুব কম পানি খায়। ভালোভাবে খাওয়ানোর সহজ উপায়।",
                    """
                    **বিড়ালের মাংস দরকার**
                    - বিড়াল পুরোপুরি মাংসাশী প্রাণী। সম্পূর্ণ ও সুষম বিড়ালের খাবার দিন। কুকুরের খাবার বা নিরামিষ খাবারে তাদের প্রয়োজন মেটে না।

                    **খাবারের সময়**
                    - অনেক বিড়াল সারা দিনে কয়েকবার অল্প অল্প করে খেতে পছন্দ করে।
                    - প্যাকেটের নির্দেশনা দিয়ে শুরু করুন, আর বিড়ালের ওজন বাড়লে বা কমলে পশুচিকিৎসককে জিজ্ঞেস করুন।

                    **পানি**
                    - অনেক বিড়াল খুব কম পানি খায়। ভেজা খাবার (ওয়েট ফুড) খাবারের সাথে পানি যোগ করে।
                    - পানির বাটি খাবার ও লিটার বক্স থেকে দূরে রাখুন। কিছু বিড়াল চওড়া, অগভীর বাটি বা চলমান পানি পছন্দ করে।
                    - দুধের দরকার নেই। অনেক প্রাপ্তবয়স্ক বিড়াল দুধ ঠিকমতো হজম করতে পারে না এবং ডায়রিয়া হয়। পানিই সবচেয়ে ভালো পানীয়।

                    **খাবার বদলানো**
                    - পুরোনো ও নতুন খাবার মিশিয়ে প্রায় এক সপ্তাহ ধরে ধীরে ধীরে খাবার বদলান।

                    **কখন পশুচিকিৎসককে ডাকবেন**
                    - বিড়াল এক দিনের বেশি না খেলে গুরুতর অসুস্থ হয়ে পড়তে পারে। দ্রুত পশুচিকিৎসকের সাথে যোগাযোগ করুন।"""),

            // ---------- 3. Dog grooming ----------
            new Guide(
                    "Brushing and bathing your dog",
                    "A simple grooming routine for coat, ears, nails and teeth that keeps your dog comfortable.",
                    """
                    **Brushing**
                    - Short coats: brush about once a week. Long or thick coats: several times a week.
                    - While brushing, check for tangles, ticks, fleas, cuts and new lumps.

                    **Bathing**
                    - Bathe only when needed. Use a shampoo made for dogs; human shampoo can irritate their skin.
                    - Rinse out all the shampoo and dry your dog well, especially in cool weather.
                    - Keep water out of the ears.

                    **Ears, nails and teeth**
                    - Look at the ears every week. Redness, a bad smell or a lot of scratching needs a vet check.
                    - Trim nails when you hear them click on the floor. Cut only the tip to avoid the sensitive quick. Ask a groomer or vet to show you how.
                    - Brush teeth with a toothpaste made for dogs. Never use human toothpaste.

                    **Make it pleasant**
                    - Keep sessions short and give praise or a small treat, so your dog learns to enjoy grooming.""",
                    ResourceCategory.GROOMING, "Dog", "how to groom a dog at home brushing bathing",
                    "কুকুরকে ব্রাশ করা ও গোসল করানো",
                    "লোম, কান, নখ ও দাঁতের যত্নের একটি সহজ রুটিন, যা আপনার কুকুরকে আরামে রাখে।",
                    """
                    **ব্রাশ করা**
                    - ছোট লোম: সপ্তাহে প্রায় একবার ব্রাশ করুন। লম্বা বা ঘন লোম: সপ্তাহে কয়েকবার।
                    - ব্রাশ করার সময় জট, আঁটুলি (টিক), মাছি (ফ্লি), কাটা দাগ ও নতুন কোনো ফোলা আছে কি না দেখুন।

                    **গোসল**
                    - প্রয়োজন হলেই গোসল করান। কুকুরের জন্য তৈরি শ্যাম্পু ব্যবহার করুন; মানুষের শ্যাম্পু তাদের ত্বকে জ্বালা করতে পারে।
                    - সব শ্যাম্পু ভালো করে ধুয়ে ফেলুন এবং কুকুরকে ভালোভাবে শুকিয়ে নিন, বিশেষ করে ঠান্ডা আবহাওয়ায়।
                    - কানে যেন পানি না ঢোকে।

                    **কান, নখ ও দাঁত**
                    - প্রতি সপ্তাহে কান দেখুন। লাল ভাব, দুর্গন্ধ বা খুব বেশি চুলকানো থাকলে পশুচিকিৎসককে দেখান।
                    - মেঝেতে নখের খটখট শব্দ শুনলে নখ কাটুন। সংবেদনশীল অংশ (কুইক) এড়াতে শুধু ডগা কাটুন। কীভাবে করবেন তা গ্রুমার বা পশুচিকিৎসকের কাছ থেকে শিখে নিন।
                    - কুকুরের জন্য তৈরি টুথপেস্ট দিয়ে দাঁত ব্রাশ করুন। মানুষের টুথপেস্ট কখনোই ব্যবহার করবেন না।

                    **আনন্দদায়ক করুন**
                    - প্রতিবার অল্প সময় নিন এবং প্রশংসা বা ছোট্ট ট্রিট দিন, যাতে কুকুর গ্রুমিং উপভোগ করতে শেখে।"""),

            // ---------- 4. Cat grooming ----------
            new Guide(
                    "Grooming your cat: brushing, nails and teeth",
                    "Cats clean themselves, but a little help with brushing, nails and teeth keeps them healthy.",
                    """
                    **Brushing**
                    - Brushing removes loose hair and reduces hairballs. Long-haired cats need brushing every day, short-haired cats about once a week.
                    - Most cats rarely need a bath.

                    **Nails and scratching**
                    - Trim only the clear tip of the nail, never the pink part. Ask your vet to show you how.
                    - Give your cat a sturdy scratching post so they can keep their claws healthy.

                    **Teeth**
                    - Use only toothpaste made for cats. Ask for a dental check at the yearly vet visit.

                    **Watch for changes**
                    - A cat that suddenly stops grooming, or licks one spot until the fur is gone, may be in pain or unwell. Book a vet visit.

                    **Make it pleasant**
                    - Keep sessions short, stay gentle and reward calm behaviour.""",
                    ResourceCategory.GROOMING, "Cat", "how to groom a cat brush trim nails",
                    "বিড়ালের যত্ন: ব্রাশ, নখ ও দাঁত",
                    "বিড়াল নিজেই নিজেকে পরিষ্কার রাখে, তবে ব্রাশ, নখ ও দাঁতের যত্নে একটু সাহায্য তাদের সুস্থ রাখে।",
                    """
                    **ব্রাশ করা**
                    - ব্রাশ করলে ঝরে পড়া লোম দূর হয় এবং পেটে লোমের দলা (হেয়ারবল) কম হয়। লম্বা লোমের বিড়ালকে প্রতিদিন, ছোট লোমের বিড়ালকে সপ্তাহে প্রায় একবার ব্রাশ করুন।
                    - বেশিরভাগ বিড়ালের খুব কমই গোসলের দরকার হয়।

                    **নখ ও আঁচড়ানো**
                    - নখের শুধু স্বচ্ছ ডগা কাটুন, গোলাপি অংশ কখনোই নয়। কীভাবে করবেন তা পশুচিকিৎসকের কাছ থেকে শিখে নিন।
                    - বিড়ালকে একটি মজবুত স্ক্র্যাচিং পোস্ট দিন, যাতে তারা নখ সুস্থ রাখতে পারে।

                    **দাঁত**
                    - শুধু বিড়ালের জন্য তৈরি টুথপেস্ট ব্যবহার করুন। বার্ষিক চেকআপে দাঁত পরীক্ষা করাতে বলুন।

                    **পরিবর্তন খেয়াল করুন**
                    - বিড়াল হঠাৎ নিজেকে পরিষ্কার করা বন্ধ করলে, বা এক জায়গা এত চাটে যে লোম উঠে যায়, তাহলে ব্যথা বা অসুস্থতা থাকতে পারে। পশুচিকিৎসকের কাছে নিয়ে যান।

                    **আনন্দদায়ক করুন**
                    - অল্প সময় নিন, কোমল থাকুন এবং শান্ত আচরণের জন্য পুরস্কার দিন।"""),

            // ---------- 5. First aid: poisoning ----------
            new Guide(
                    "First aid: if your pet eats something poisonous",
                    "What to do in the first minutes after your pet swallows something harmful, and what not to do.",
                    """
                    **This is an emergency. Contact your vet or the nearest animal emergency clinic immediately.**

                    **Right away**
                    - Move your pet away from the substance and remove anything still within reach.
                    - Note what was eaten, roughly how much, and when.
                    - Keep the packaging, label or a photo of the plant to show the vet.

                    **Do not**
                    - Do not make your pet vomit unless a vet tells you to. Some substances do more damage coming back up.
                    - Do not give milk, oil, salt water or home remedies.
                    - Never give human medicines to a pet.

                    **Signs to tell the vet about**
                    - Vomiting, drooling, shaking, seizures, weakness, wobbly walking or trouble breathing.
                    - Do not wait for signs to appear before calling. Many poisons act hours later.""",
                    ResourceCategory.FIRST_AID, "All", "pet first aid poisoning what to do",
                    "প্রাথমিক চিকিৎসা: পোষা প্রাণী বিষাক্ত কিছু খেয়ে ফেললে",
                    "পোষা প্রাণী ক্ষতিকর কিছু গিলে ফেলার পর প্রথম কয়েক মিনিটে কী করবেন এবং কী করবেন না।",
                    """
                    **এটি জরুরি অবস্থা। এখনই আপনার পশুচিকিৎসক বা নিকটতম পশু জরুরি ক্লিনিকে যোগাযোগ করুন।**

                    **সঙ্গে সঙ্গে**
                    - পোষা প্রাণীকে ওই জিনিস থেকে সরিয়ে নিন এবং নাগালের মধ্যে যা আছে তা সরিয়ে ফেলুন।
                    - কী খেয়েছে, আনুমানিক কতটুকু এবং কখন খেয়েছে তা লিখে রাখুন।
                    - পশুচিকিৎসককে দেখানোর জন্য প্যাকেট, লেবেল বা গাছের ছবি রেখে দিন।

                    **যা করবেন না**
                    - পশুচিকিৎসক না বললে বমি করানোর চেষ্টা করবেন না। কিছু জিনিস বমির সাথে ফিরে এলে আরও বেশি ক্ষতি করে।
                    - দুধ, তেল, লবণ পানি বা ঘরোয়া টোটকা দেবেন না।
                    - পোষা প্রাণীকে কখনোই মানুষের ওষুধ দেবেন না।

                    **যে লক্ষণগুলো পশুচিকিৎসককে জানাবেন**
                    - বমি, লালা ঝরা, কাঁপুনি, খিঁচুনি, দুর্বলতা, টলমল করে হাঁটা বা শ্বাসকষ্ট।
                    - লক্ষণ দেখা দেওয়ার অপেক্ষা না করে এখনই ফোন করুন। অনেক বিষ কয়েক ঘণ্টা পরে কাজ করে।"""),

            // ---------- 6. First aid: heatstroke ----------
            new Guide(
                    "First aid: heatstroke in dogs and cats",
                    "How to spot heatstroke, how to start cooling your pet safely, and how to prevent it in hot weather.",
                    """
                    **Heatstroke can kill quickly. Contact your vet immediately and start cooling your pet on the way.**

                    **Signs**
                    - Heavy panting, drooling, very red or pale gums, weakness, vomiting, confusion or collapse.

                    **While you get help**
                    - Move your pet into shade or a cool room with a fan.
                    - Wet the body with cool water, not ice-cold water. Ice water can make things worse.
                    - Offer small sips of cool water, but never force water into the mouth.
                    - Go to the vet even if your pet seems to recover. Damage inside the body can show up later.

                    **Prevention**
                    - Never leave a pet in a parked car, even for a few minutes.
                    - Walk dogs early in the morning or in the evening. Test the pavement with the back of your hand.
                    - Always provide shade and fresh water.
                    - Flat-faced breeds (such as pugs and Persian cats), older pets and overweight pets are at higher risk.""",
                    ResourceCategory.FIRST_AID, "All", "heatstroke in dogs and cats first aid",
                    "প্রাথমিক চিকিৎসা: কুকুর ও বিড়ালের হিটস্ট্রোক",
                    "হিটস্ট্রোক কীভাবে চিনবেন, কীভাবে নিরাপদে পোষা প্রাণীকে ঠান্ডা করা শুরু করবেন এবং গরমে কীভাবে প্রতিরোধ করবেন।",
                    """
                    **হিটস্ট্রোক দ্রুত প্রাণ কেড়ে নিতে পারে। এখনই পশুচিকিৎসকের সাথে যোগাযোগ করুন এবং যাওয়ার পথেই পোষা প্রাণীকে ঠান্ডা করা শুরু করুন।**

                    **লক্ষণ**
                    - খুব জোরে হাঁপানো, লালা ঝরা, মাড়ি খুব লাল বা ফ্যাকাশে হওয়া, দুর্বলতা, বমি, বিভ্রান্ত আচরণ বা পড়ে যাওয়া।

                    **সাহায্য পাওয়ার আগ পর্যন্ত**
                    - পোষা প্রাণীকে ছায়ায় বা ফ্যান চলা ঠান্ডা ঘরে নিয়ে যান।
                    - শরীর ঠান্ডা পানি দিয়ে ভিজিয়ে দিন, বরফ-ঠান্ডা পানি নয়। বরফ পানি অবস্থা আরও খারাপ করতে পারে।
                    - অল্প অল্প করে ঠান্ডা পানি খেতে দিন, কিন্তু জোর করে মুখে পানি দেবেন না।
                    - পোষা প্রাণী সুস্থ মনে হলেও পশুচিকিৎসকের কাছে যান। শরীরের ভেতরের ক্ষতি পরে প্রকাশ পেতে পারে।

                    **প্রতিরোধ**
                    - পার্ক করা গাড়িতে কখনোই পোষা প্রাণী রেখে যাবেন না, কয়েক মিনিটের জন্যও না।
                    - কুকুরকে ভোরে বা সন্ধ্যায় হাঁটাতে নিন। হাতের পিঠ দিয়ে রাস্তার তাপ পরীক্ষা করুন।
                    - সবসময় ছায়া ও তাজা পানির ব্যবস্থা রাখুন।
                    - চ্যাপ্টা মুখের জাত (যেমন পাগ ও পারসিয়ান বিড়াল), বয়স্ক এবং বেশি ওজনের পোষা প্রাণীর ঝুঁকি বেশি।"""),

            // ---------- 7. Safety: toxic foods and plants ----------
            new Guide(
                    "Foods and household items that are dangerous for pets",
                    "Common foods, plants and household products that can poison dogs and cats, and how to store them safely.",
                    """
                    **Foods to keep away from pets**
                    - Chocolate, coffee, tea and other drinks with caffeine.
                    - Grapes and raisins (very dangerous for dogs).
                    - Onions, garlic and chives, raw or cooked (dogs and cats).
                    - Xylitol, a sweetener found in sugar-free gum, sweets and some peanut butters.
                    - Alcohol and raw bread dough.
                    - Cooked bones, which can splinter.

                    **Plants**
                    - Lilies are extremely dangerous for cats. Even pollen or water from the vase can cause kidney failure.

                    **Household items**
                    - Human medicines: never give them to pets unless your vet tells you to.
                    - Rat poison, insect killers and cleaning products: store them shut away, out of reach.

                    **If your pet eats any of these, contact your vet immediately, even if your pet seems fine.**""",
                    ResourceCategory.SAFETY, "All", "foods toxic to dogs and cats",
                    "পোষা প্রাণীর জন্য বিপজ্জনক খাবার ও ঘরের জিনিস",
                    "যেসব সাধারণ খাবার, গাছ ও ঘরের জিনিস কুকুর ও বিড়ালের জন্য বিষাক্ত হতে পারে এবং কীভাবে নিরাপদে রাখবেন।",
                    """
                    **যে খাবারগুলো পোষা প্রাণী থেকে দূরে রাখবেন**
                    - চকলেট, কফি, চা এবং ক্যাফেইনযুক্ত অন্যান্য পানীয়।
                    - আঙুর ও কিশমিশ (কুকুরের জন্য খুবই বিপজ্জনক)।
                    - পেঁয়াজ, রসুন ও পেঁয়াজকলি, কাঁচা বা রান্না করা (কুকুর ও বিড়াল উভয়ের জন্য)।
                    - জাইলিটল, যা চিনিমুক্ত চুইংগাম, মিষ্টি ও কিছু পিনাট বাটারে থাকে।
                    - অ্যালকোহল এবং কাঁচা রুটির খামির।
                    - রান্না করা হাড়, যা ভেঙে ধারালো টুকরো হতে পারে।

                    **গাছ**
                    - লিলি ফুল বিড়ালের জন্য মারাত্মক বিপজ্জনক। এর পরাগ বা ফুলদানির পানিও কিডনি বিকল করে দিতে পারে।

                    **ঘরের জিনিস**
                    - মানুষের ওষুধ: পশুচিকিৎসক না বললে কখনোই পোষা প্রাণীকে দেবেন না।
                    - ইঁদুরের বিষ, কীটনাশক ও পরিষ্কারক দ্রব্য: বন্ধ করে নাগালের বাইরে রাখুন।

                    **পোষা প্রাণী এর কোনোটি খেয়ে ফেললে এখনই পশুচিকিৎসকের সাথে যোগাযোগ করুন, সুস্থ মনে হলেও।**"""),

            // ---------- 8. Safety: fireworks, festivals, storms ----------
            new Guide(
                    "Keeping pets safe during fireworks, festivals and storms",
                    "Loud noises and crowds frighten many pets. How to keep them calm, safe and from running away.",
                    """
                    **Before the noise starts**
                    - Walk dogs before dark and bring all pets indoors.
                    - Make sure your pet wears an ID tag (such as a Pettis QR tag). Frightened pets often run away.
                    - Close windows and curtains and play soft background music or TV to mask the noise.

                    **During**
                    - Let your pet hide in a quiet, safe spot. Do not pull them out.
                    - Stay calm. It is fine to comfort a scared pet.
                    - Keep pets away from crowds, decorations, candles, sweets and festival food.

                    **Long term**
                    - If your pet panics every time, talk to your vet about ways to help.
                    - Never give your pet sleeping pills or calming medicines meant for people.""",
                    ResourceCategory.SAFETY, "All", "how to calm a dog during fireworks",
                    "আতশবাজি, উৎসব ও ঝড়ের সময় পোষা প্রাণীকে নিরাপদ রাখা",
                    "জোরালো শব্দ ও ভিড়ে অনেক পোষা প্রাণী ভয় পায়। কীভাবে তাদের শান্ত ও নিরাপদ রাখবেন এবং পালিয়ে যাওয়া ঠেকাবেন।",
                    """
                    **শব্দ শুরুর আগে**
                    - সন্ধ্যার আগে কুকুরকে হাঁটিয়ে আনুন এবং সব পোষা প্রাণীকে ঘরের ভেতরে নিয়ে আসুন।
                    - পোষা প্রাণীর গলায় পরিচয় ট্যাগ (যেমন Pettis QR ট্যাগ) আছে কি না নিশ্চিত করুন। ভয় পেয়ে অনেক পোষা প্রাণী পালিয়ে যায়।
                    - জানালা ও পর্দা বন্ধ করুন এবং শব্দ ঢাকতে হালকা গান বা টিভি চালিয়ে রাখুন।

                    **চলাকালীন**
                    - পোষা প্রাণীকে শান্ত, নিরাপদ জায়গায় লুকিয়ে থাকতে দিন। টেনে বের করবেন না।
                    - নিজে শান্ত থাকুন। ভয় পাওয়া পোষা প্রাণীকে আদর করে সান্ত্বনা দেওয়া ঠিক আছে।
                    - পোষা প্রাণীকে ভিড়, সাজসজ্জা, মোমবাতি, মিষ্টি ও উৎসবের খাবার থেকে দূরে রাখুন।

                    **দীর্ঘমেয়াদে**
                    - প্রতিবারই খুব আতঙ্কিত হলে কীভাবে সাহায্য করা যায় তা নিয়ে পশুচিকিৎসকের সাথে কথা বলুন।
                    - মানুষের ঘুমের ওষুধ বা শান্ত করার ওষুধ কখনোই পোষা প্রাণীকে দেবেন না।"""),

            // ---------- 9. Dog training ----------
            new Guide(
                    "House-training your puppy",
                    "A calm, reward-based routine that teaches a puppy where to go to the toilet.",
                    """
                    **Take them out often**
                    - After waking up, after meals, after play, and every one to two hours for young puppies.
                    - Use the same spot each time and a short, calm cue word.

                    **Reward right away**
                    - Praise or give a small treat within a few seconds of your puppy finishing outside.

                    **Accidents happen**
                    - Never punish your puppy or rub their nose in it. It only teaches them to hide.
                    - Clean accidents with an enzyme cleaner so the smell does not invite them back.

                    **Routine helps**
                    - Feed at the same times every day.
                    - Supervise indoors. When you cannot watch, use a small safe area or a crate, never as a punishment.

                    **Be patient**
                    - Most puppies learn over several weeks to a few months.
                    - If a trained dog starts having accidents again, see your vet: it can be a sign of a health problem.""",
                    ResourceCategory.TRAINING, "Dog", "puppy potty training positive reinforcement",
                    "কুকুরছানাকে টয়লেট ট্রেনিং দেওয়া",
                    "একটি শান্ত, পুরস্কারভিত্তিক রুটিন যা কুকুরছানাকে শেখায় কোথায় টয়লেট করতে হবে।",
                    """
                    **বারবার বাইরে নিয়ে যান**
                    - ঘুম থেকে ওঠার পর, খাওয়ার পর, খেলার পর এবং ছোট ছানাদের প্রতি এক থেকে দুই ঘণ্টা পরপর।
                    - প্রতিবার একই জায়গা এবং একটি ছোট, শান্ত সংকেত শব্দ ব্যবহার করুন।

                    **সঙ্গে সঙ্গে পুরস্কার দিন**
                    - বাইরে কাজ শেষ করার কয়েক সেকেন্ডের মধ্যে প্রশংসা করুন বা ছোট্ট ট্রিট দিন।

                    **দুর্ঘটনা হতেই পারে**
                    - কখনোই শাস্তি দেবেন না বা নাক ঘষে দেবেন না। এতে শুধু লুকিয়ে করতে শেখে।
                    - এনজাইম ক্লিনার দিয়ে জায়গা পরিষ্কার করুন, যাতে গন্ধে আবার সেখানে না যায়।

                    **রুটিন সাহায্য করে**
                    - প্রতিদিন একই সময়ে খাওয়ান।
                    - ঘরে নজরে রাখুন। নজর রাখতে না পারলে একটি ছোট নিরাপদ জায়গা বা ক্রেট ব্যবহার করুন, কখনোই শাস্তি হিসেবে নয়।

                    **ধৈর্য ধরুন**
                    - বেশিরভাগ ছানা কয়েক সপ্তাহ থেকে কয়েক মাসের মধ্যে শিখে যায়।
                    - প্রশিক্ষিত কুকুর আবার ঘরে টয়লেট করা শুরু করলে পশুচিকিৎসককে দেখান: এটি অসুস্থতার লক্ষণ হতে পারে।"""),

            // ---------- 10. Cat behaviour ----------
            new Guide(
                    "Understanding your cat's body language",
                    "What your cat's tail, ears, eyes and purring are telling you, and when a change in behaviour matters.",
                    """
                    **Happy and relaxed**
                    - Tail held straight up: a friendly greeting.
                    - Slow blinks: your cat feels safe. Try blinking slowly back.
                    - Lying on the back with the belly showing: trust, but not always an invitation to touch the belly.

                    **Unsure or upset**
                    - Flattened ears, a puffed-up tail or hissing: your cat is scared. Give space and never punish.
                    - A tail that twitches or swishes while you pet them: they have had enough. Stop and let them go.

                    **Purring**
                    - Usually means contentment, but cats also purr when they are stressed or in pain.

                    **When to see a vet**
                    - New hiding, new aggression, or using places outside the litter box can be signs of illness or pain.""",
                    ResourceCategory.BEHAVIOUR, "Cat", "cat body language explained",
                    "বিড়ালের শারীরিক ভাষা বোঝা",
                    "বিড়ালের লেজ, কান, চোখ ও গরগর শব্দ আপনাকে কী বলছে, আর কখন আচরণের পরিবর্তন গুরুত্বপূর্ণ।",
                    """
                    **খুশি ও শান্ত**
                    - লেজ সোজা উপরে তোলা: বন্ধুত্বপূর্ণ অভ্যর্থনা।
                    - ধীরে ধীরে চোখ পিটপিট করা: বিড়াল নিরাপদ বোধ করছে। আপনিও ধীরে চোখ পিটপিট করে দেখুন।
                    - চিত হয়ে পেট দেখিয়ে শোয়া: বিশ্বাসের চিহ্ন, তবে সবসময় পেটে হাত দেওয়ার আমন্ত্রণ নয়।

                    **অনিশ্চিত বা বিরক্ত**
                    - কান চ্যাপ্টা, লেজ ফোলানো বা ফোঁস ফোঁস করা: বিড়াল ভয় পেয়েছে। জায়গা দিন এবং কখনোই শাস্তি দেবেন না।
                    - আদর করার সময় লেজ নড়াচড়া বা ঝাপটানো: তার যথেষ্ট হয়েছে। থামুন এবং যেতে দিন।

                    **গরগর শব্দ**
                    - সাধারণত সন্তুষ্টি বোঝায়, তবে বিড়াল চাপে থাকলে বা ব্যথা পেলেও গরগর করে।

                    **কখন পশুচিকিৎসককে দেখাবেন**
                    - নতুন করে লুকিয়ে থাকা, হঠাৎ আক্রমণাত্মক হওয়া বা লিটার বক্সের বাইরে টয়লেট করা অসুস্থতা বা ব্যথার লক্ষণ হতে পারে।"""),

            // ---------- 11. Health: when to see a vet ----------
            new Guide(
                    "Signs your pet needs to see a vet",
                    "Which symptoms are an emergency, which need a vet visit soon, and the routine care every pet needs.",
                    """
                    **Emergency: go to a vet immediately**
                    - Trouble breathing, collapse or a seizure.
                    - Heavy bleeding, or a pet that was hit by a vehicle or fell from a height.
                    - Suspected poisoning.
                    - A swollen, hard belly, especially in dogs.
                    - Straining to pass urine with little or nothing coming out, especially in male cats.

                    **Book a vet visit soon**
                    - Not eating for more than a day.
                    - Vomiting or diarrhoea lasting more than a day, or with blood.
                    - Drinking or urinating much more than usual.
                    - Limping, weight loss, coughing, itchy skin, or discharge from the eyes or ears.
                    - Sudden changes in behaviour.

                    **Routine care**
                    - A health check at least once a year, and up-to-date vaccinations. You can track them in Pettis.
                    - When in doubt, call your vet.""",
                    ResourceCategory.HEALTH, "All", "signs your pet needs to see a vet",
                    "যে লক্ষণ দেখলে পোষা প্রাণীকে পশুচিকিৎসকের কাছে নিতে হবে",
                    "কোন লক্ষণ জরুরি অবস্থা, কোনগুলোর জন্য শিগগিরই পশুচিকিৎসক দেখাতে হবে এবং প্রতিটি পোষা প্রাণীর নিয়মিত যত্ন।",
                    """
                    **জরুরি: এখনই পশুচিকিৎসকের কাছে যান**
                    - শ্বাসকষ্ট, পড়ে যাওয়া বা খিঁচুনি।
                    - প্রচুর রক্তপাত, অথবা গাড়ির ধাক্কা খাওয়া বা উঁচু থেকে পড়ে যাওয়া।
                    - বিষাক্ত কিছু খেয়েছে বলে সন্দেহ।
                    - ফোলা, শক্ত পেট, বিশেষ করে কুকুরের।
                    - প্রস্রাব করার জন্য জোর দিচ্ছে কিন্তু খুব কম বা কিছুই বের হচ্ছে না, বিশেষ করে পুরুষ বিড়ালের।

                    **শিগগিরই পশুচিকিৎসক দেখান**
                    - এক দিনের বেশি না খাওয়া।
                    - এক দিনের বেশি বমি বা ডায়রিয়া, অথবা রক্ত দেখা গেলে।
                    - স্বাভাবিকের চেয়ে অনেক বেশি পানি খাওয়া বা প্রস্রাব করা।
                    - খুঁড়িয়ে হাঁটা, ওজন কমে যাওয়া, কাশি, চুলকানি, অথবা চোখ বা কান থেকে তরল বের হওয়া।
                    - হঠাৎ আচরণে পরিবর্তন।

                    **নিয়মিত যত্ন**
                    - বছরে অন্তত একবার স্বাস্থ্য পরীক্ষা এবং সময়মতো টিকা। Pettis-এ এগুলোর হিসাব রাখতে পারেন।
                    - সন্দেহ হলে পশুচিকিৎসককে ফোন করুন।"""),

            // ---------- 12. Rabbit care ----------
            new Guide(
                    "Rabbit care basics: hay, space and health checks",
                    "Rabbits need lots of hay, room to move and daily attention. The essentials for a healthy rabbit.",
                    """
                    **Diet**
                    - Unlimited fresh hay should make up most of the diet. It keeps the gut moving and wears down teeth, which never stop growing.
                    - Add fresh leafy greens every day and a small amount of rabbit pellets.
                    - Fruit and carrots are sugary: give them only as small, occasional treats.
                    - Fresh water must always be available.

                    **Space and company**
                    - Rabbits need room to hop, run and stand up, plus time outside the cage every day.
                    - Rabbits are social and are often happier with a neutered rabbit companion.

                    **Handling**
                    - Always support the back legs and bottom. Never pick a rabbit up by the ears.

                    **Urgent warning signs: contact a vet immediately**
                    - A rabbit that stops eating or stops passing droppings, even for part of a day, needs a vet straight away.
                    - Rabbits overheat easily. Keep them cool and in the shade in hot weather.""",
                    ResourceCategory.HEALTH, "Rabbit", "rabbit care for beginners hay diet",
                    "খরগোশের যত্নের মূল কথা: খড়, জায়গা ও স্বাস্থ্য পরীক্ষা",
                    "খরগোশের প্রচুর খড়, চলাফেরার জায়গা ও প্রতিদিনের মনোযোগ দরকার। সুস্থ খরগোশের জন্য যা জানা জরুরি।",
                    """
                    **খাবার**
                    - খাবারের বেশিরভাগ অংশ হওয়া উচিত অফুরন্ত তাজা খড় (হে)। এটি হজম সচল রাখে এবং দাঁত ক্ষয় করে, যা সারাজীবন বাড়তে থাকে।
                    - প্রতিদিন তাজা সবুজ শাকপাতা এবং অল্প পরিমাণে খরগোশের পেলেট দিন।
                    - ফল ও গাজরে চিনি বেশি: মাঝে মাঝে অল্প পরিমাণে ট্রিট হিসেবে দিন।
                    - সবসময় তাজা পানি রাখতে হবে।

                    **জায়গা ও সঙ্গী**
                    - খরগোশের লাফানো, দৌড়ানো ও সোজা হয়ে দাঁড়ানোর জায়গা দরকার, আর প্রতিদিন খাঁচার বাইরে কিছু সময়।
                    - খরগোশ সামাজিক প্রাণী এবং প্রায়ই একজন খোজা করা খরগোশ সঙ্গী পেলে বেশি ভালো থাকে।

                    **কোলে নেওয়া**
                    - সবসময় পেছনের পা ও নিচের অংশে হাত দিয়ে ধরুন। কখনোই কান ধরে তুলবেন না।

                    **জরুরি সতর্কতা: এখনই পশুচিকিৎসকের সাথে যোগাযোগ করুন**
                    - খরগোশ খাওয়া বন্ধ করলে বা মলত্যাগ বন্ধ হয়ে গেলে, দিনের কিছু সময়ের জন্য হলেও, সঙ্গে সঙ্গে পশুচিকিৎসকের কাছে নিতে হবে।
                    - খরগোশ সহজেই অতিরিক্ত গরমে কষ্ট পায়। গরমে তাদের ঠান্ডা ও ছায়ায় রাখুন।"""));
}
