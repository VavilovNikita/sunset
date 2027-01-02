-- The order the hotel wants its menu categories in. A category is free text on each item, so the order is kept beside
-- the items, by the category's own spelling. One without a row comes after those that have one, by name.
CREATE TABLE "MenuCategoryPosition" (
    "category" text PRIMARY KEY,
    "position" integer NOT NULL
);
