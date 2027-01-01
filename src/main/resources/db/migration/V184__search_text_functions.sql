-- Free-text search of bookings and guests: how a name and a phone number are compared. The same two rules are
-- applied to what was typed in com.sunsetbeach.util.SearchText - change the two together.

-- Lower case, accents removed ("Müller" -> "muller"). Only Latin combining marks are dropped, so Thai vowels and
-- tone marks stay.
CREATE OR REPLACE FUNCTION sunset_search_text(value text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
AS $$
    SELECT replace(replace(replace(replace(
        regexp_replace(normalize(lower(value), NFD), '[\u0300-\u036f]', '', 'g'),
        'ß', 'ss'), 'ø', 'o'), 'ł', 'l'), 'đ', 'd')
$$;

-- The digits only.
CREATE OR REPLACE FUNCTION sunset_digits(value text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
AS $$
    SELECT regexp_replace(value, '[^0-9]', '', 'g')
$$;
