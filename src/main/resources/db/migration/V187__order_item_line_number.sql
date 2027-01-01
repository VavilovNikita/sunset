-- The order lines were added in. createdAt alone cannot say it: the lines of one basket are written in the same
-- millisecond, and the tie used to be broken by the random id - so a guest's "soup, main, dessert" came out of the
-- kitchen printer shuffled. Existing lines keep their createdAt order; the number only breaks ties.
CREATE SEQUENCE "OrderItem_lineNo_seq";
ALTER TABLE "OrderItem" ADD COLUMN "lineNo" BIGINT NOT NULL DEFAULT nextval('"OrderItem_lineNo_seq"');
ALTER SEQUENCE "OrderItem_lineNo_seq" OWNED BY "OrderItem"."lineNo";
