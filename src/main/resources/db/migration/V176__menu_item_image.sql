-- One photo per menu item, stored like room photos (uploads/menu/{id}/...). The credit columns say
-- where a found photo comes from; all four stay NULL for an item without a photo or with the
-- hotel's own.
ALTER TABLE "MenuItem"
    ADD COLUMN "imagePath"      text,
    ADD COLUMN "imageCredit"    varchar(200),
    ADD COLUMN "imageLicense"   varchar(60),
    ADD COLUMN "imageSourceUrl" varchar(500);
