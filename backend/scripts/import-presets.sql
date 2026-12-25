-- Импорт пресетов напрямую в БД
-- Использовать: docker exec -i designgen-postgres psql -U design -d design_gen < scripts/import-presets.sql

INSERT INTO designgen.design_preset (name, slug, description, prompt, negative_prompt, style, mood, room_type, usage_count, active, priority)
VALUES
    ('Скандинавский минимализм', 'scandinavian-minimal', 'Светлые тона, натуральные материалы, функциональность', 
     'scandinavian minimalism, white oak flooring, off-white walls, soft gray accents, warm beige textiles, hygge atmosphere, functional furniture, clean geometric lines, ample natural light, indoor plants, sheepskin rug, chunky knit throws, wooden elements, neutral palette, cozy reading nook, minimalist art, simple pendant lights, scandinavian design icons, open shelving, natural textures, woven baskets, ceramic vases, dried flowers',
     'clutter, heavy furniture, ornate details, dark colors, traditional style, cold atmosphere, industrial elements, bright neon, excessive decoration, patterned wallpaper, velvet, gold, marble, crystal, lace, frills, dark wood, busy patterns',
     'Скандинавский', 'Спокойный, уютный', 'Гостиная', 0, true, 1),

    ('Современная классика', 'modern-classic', 'Элегантность, симметрия, благородные материалы',
     'modern classic interior, high-end furniture, sophisticated elegance, neutral palette with gold accents, marble surfaces, crystal chandeliers, velvet upholstery, wainscoting, crown molding, parquet flooring, French doors, custom millwork, antique mirrors, classic artwork, refined atmosphere, tailored curtains, elegant lighting, timeless design, luxurious textiles, silk cushions, wool rugs',
     'clutter, industrial, rustic, too modern, minimalist, cheap materials, plastic, messy arrangement, dark gloomy colors, overly ornate, gaudy, cheap fabrics, laminate, vinyl, clashing patterns, mismatched furniture',
     'Классический', 'Элегантный, роскошный', 'Гостиная', 0, true, 2),

    ('Лофт индустриальный', 'industrial-loft', 'Индустриальный шик, открытые пространства, грубые текстуры',
     'industrial loft, exposed brick walls, polished concrete floors, steel beams, factory windows, metal piping, Edison bulbs, rustic reclaimed wood, leather furniture, minimalist decor, urban aesthetic, open floor plan, high ceilings, raw materials, vintage machinery elements, dark metal accents, warm wood tones, statement lighting, oversized windows, city views, modern art, bar stools, pendant lamps',
     'clutter, soft colors, traditional furniture, floral patterns, organic materials, rustic country style, delicate furniture, pastel colors, ornate details, heavy curtains, carpet, suburban style, cozy homeliness, cottage core',
     'Индустриальный', 'Смелый, урбанистический', 'Лофт', 0, true, 3),

    ('Богемный шик', 'bohemian-chic', 'Эклектика, этника, яркие акценты, много текстиля',
     'bohemian chic, eclectic style, vibrant patterns, layered textiles, rattan furniture, macrame wall hangings, colorful cushions, kilim rugs, indoor plants, hanging chairs, global decor, artistic details, vintage finds, ethnic prints, clay pots, woven baskets, dream catchers, candles, lanterns, cozy atmosphere, creative chaos, cultural artifacts, natural textures, warm earthy tones, boho vibes',
     'empty, sterile, cold, modern, minimal, corporate, matching sets, symmetrical arrangements, lack of texture, plain surfaces, uniform, bland, boring, lifeless, clinical',
     'Богемный', 'Творческий, свободный', 'Гостиная', 0, true, 4),

    ('Японский минимализм', 'japanese-minimal', 'Дзен, натуральные материалы, минимализм',
     'japanese minimalism, zen interior, natural materials, clean lines, uncluttered spaces, tatami mats, shoji screens, sliding doors, wood accents, stone elements, indoor garden, bonsai, ikebana, water features, soft lighting, neutral earth tones, wabi-sabi aesthetic, simple furniture, organic textures, harmony, balance, peaceful atmosphere, meditation space, calligraphy art, ceramic tea set, bamboo elements',
     'clutter, bright colors, heavy furniture, ornate details, western style, excessive decoration, dark gloomy colors, chaotic arrangement, unnecessary items, plastic, synthetic, overstuffed furniture, floral patterns, busy prints',
     'Японский', 'Спокойный, гармоничный', 'Спальня', 0, true, 5),

    ('Арт-деко', 'art-deco', 'Роскошь, геометрия, яркие контрасты',
     'art deco interior, geometric patterns, luxury materials, gold accents, velvet furniture, glamorous atmosphere, 1920s style, mirrored surfaces, stepped forms, bold lines, rich colors, exotic woods, chrome details, statement chandeliers, lacquered furniture, chevron floors, sunburst motifs, jazz age elegance, vintage charm, opulent textiles, crystal elements, modern glamour, sophisticated lighting, architectural details',
     'clutter, modern minimal, industrial, rustic, too simple, plastic materials, cheap finishes, lack of ornament, suburban style, country style, boring, bland, unadorned, peasant chic, rustic farmhouse',
     'Арт-деко', 'Роскошный, гламурный', 'Гостиная', 0, true, 6),

    ('Эко-стиль', 'eco-style', 'Природные материалы, растения, устойчивый дизайн',
     'eco style interior, sustainable design, natural materials, reclaimed wood, bamboo flooring, hemp textiles, clay pots, living walls, organic cotton, recycled furniture, solar-powered lighting, earthy colors, biophilic design, plants, natural light, non-toxic materials, green living, water features, natural stone, cork flooring, eco-friendly decor, sustainable lifestyle, zero waste, conscious design',
     'clutter, synthetic materials, industrial, urban, dark colors, plastic objects, chemical finishes, non-sustainable materials, toxic paints, vinyl, PVC, cheap plastics, disposable items, synthetic fibers, petroleum-based products',
     'Эко', 'Природный, устойчивый', 'Гостиная', 0, true, 7),

    ('Средиземноморский', 'mediterranean', 'Свет, воздух, натуральные материалы',
     'mediterranean interior, white stucco walls, terracotta tile floors, blue accents, rustic wooden beams, wrought iron details, colorful ceramic tiles, sea-inspired decor, natural light, open spaces, clay pottery, olive branches, stone walls, arched doorways, courtyard views, sea salt tones, warm sandy colors, azure accents, dried lavender, citrus trees, rustic charm, coastal elegance, Mediterranean lifestyle',
     'clutter, dark colors, heavy furniture, ornate details, traditional style, cold atmosphere, industrial elements, bright neon colors, overly modern, glass and steel, minimalist, cold sterile spaces',
     'Средиземноморский', 'Светлый, воздушный', 'Гостиная', 0, true, 8),

    ('Мидсенчури модерн', 'mid-century-modern', 'Винтаж, органические формы, яркие цвета',
     'mid-century modern, iconic furniture designs, organic shapes, bold colors, wood paneling, starburst clocks, tapered legs, geometric patterns, vibrant artwork, retro atmosphere, functional design, warm wood tones, sputnik chandeliers, egg chairs, tulip tables, eames lounge chair, nelson benches, atomic age decor, mad men style, vintage charm, timeless elegance, retro futurism, abstract art',
     'clutter, contemporary furniture, digital art, plastic materials, cold colors, minimalist, industrial elements, ultra-modern, traditional furniture, ornate, Victorian, gothic, rustic, country, shabby chic',
     'Ретро', 'Винтажный, стильный', 'Гостиная', 0, true, 9),

    ('Французский прованс', 'french-provencal', 'Романтика, винтаж, пастельные тона',
     'french provencal, rustic elegance, lavender fields, weathered wood, soft pastel colors, wrought iron details, floral fabrics, stone floors, shuttered windows, country charm, antique furniture, French country style, toile prints, glazed ceramics, linen textiles, herb gardens, vineyard views, rolling hills, cream and blue palette, vintage finds, romantic atmosphere, french flair, provincial charm, countryside retreat',
     'clutter, industrial, urban, modern, dark colors, heavy furniture, ornate details, cold atmosphere, bright neon colors, minimalist, stark, sterile, cold, impersonal, too sleek, over-polished',
     'Французский', 'Романтичный, уютный', 'Спальня', 0, true, 10),

    ('Тропический', 'tropical', 'Растения, экзотика, яркие цвета',
     'tropical interior, lush plants, palm leaves, rattan furniture, bamboo accents, vibrant colors, natural light, ocean views, island style, breezy curtains, woven textures, exotic flowers, jungle vibe, outdoor living, indoor garden, water features, shell decor, driftwood, macrame, hanging plants, colorful cushions, breezy fabrics, tropical paradise, vacation vibes, resort style',
     'clutter, dark colors, heavy furniture, ornate details, traditional style, cold atmosphere, industrial elements, gloomy, urban, concrete, steel, too minimal, sterile',
     'Тропический', 'Экзотический, яркий', 'Гостиная', 0, true, 11),

    ('Брутализм', 'brutalist', 'Минимализм, бетон, индустриальный стиль',
     'brutalist interior, exposed concrete, raw materials, monolithic forms, minimalist furniture, industrial lighting, geometric shapes, stark beauty, urban aesthetic, neutral palette, gray tones, structural honesty, functional design, concrete floors, metal accents, architectural drama, bold volumes, monochrome, textural richness, modern art, minimalist decor, industrial chic, sculptural elements, edgy design',
     'clutter, soft colors, traditional furniture, floral patterns, organic materials, cozy, homely, warm, rustic, country, cottage core, feminine, frilly, decorative, colorful, patterned',
     'Брутализм', 'Суровый, индустриальный', 'Лофт', 0, true, 12)
ON CONFLICT (slug) DO NOTHING;

-- Добавление цветовых палитр для пресетов
INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Белый', 'Бежевый', 'Светло-серый', 'Теплый древесный'])
FROM designgen.design_preset WHERE slug = 'scandinavian-minimal'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Кремовый', 'Золотой', 'Мраморный', 'Темно-синий'])
FROM designgen.design_preset WHERE slug = 'modern-classic'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Серый', 'Кирпичный', 'Черный', 'Теплый древесный', 'Металлик'])
FROM designgen.design_preset WHERE slug = 'industrial-loft'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Терракотовый', 'Бирюзовый', 'Горчичный', 'Зеленый', 'Теплые тона'])
FROM designgen.design_preset WHERE slug = 'bohemian-chic'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Бежевый', 'Древесный', 'Белый', 'Каменный', 'Зеленый'])
FROM designgen.design_preset WHERE slug = 'japanese-minimal'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Черный', 'Золотой', 'Изумрудный', 'Бордовый', 'Слоновая кость'])
FROM designgen.design_preset WHERE slug = 'art-deco'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Зеленый', 'Коричневый', 'Бежевый', 'Терракотовый', 'Натуральные тона'])
FROM designgen.design_preset WHERE slug = 'eco-style'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Белый', 'Терракотовый', 'Синий', 'Бирюзовый', 'Песочный'])
FROM designgen.design_preset WHERE slug = 'mediterranean'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Яркие цвета', 'Теплые древесные тона', 'Оранжевый', 'Бирюзовый'])
FROM designgen.design_preset WHERE slug = 'mid-century-modern'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Лавандовый', 'Кремовый', 'Бледно-голубой', 'Терракотовый'])
FROM designgen.design_preset WHERE slug = 'french-provencal'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Зеленый', 'Бирюзовый', 'Желтый', 'Терракотовый', 'Белый'])
FROM designgen.design_preset WHERE slug = 'tropical'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_color_palette (preset_id, color)
SELECT id, unnest(ARRAY['Серый', 'Черный', 'Белый', 'Бетонный'])
FROM designgen.design_preset WHERE slug = 'brutalist'
ON CONFLICT DO NOTHING;

-- Добавление ключевых слов для удаления для скандинавского пресета
INSERT INTO designgen.preset_remove_keywords (preset_id, keyword)
SELECT id, unnest(ARRAY['sofa', 'chair', 'carpet', 'curtain', 'rug'])
FROM designgen.design_preset WHERE slug = 'scandinavian-minimal'
ON CONFLICT DO NOTHING;

INSERT INTO designgen.preset_remove_keywords (preset_id, keyword)
SELECT id, unnest(ARRAY['sofa', 'table'])
FROM designgen.design_preset WHERE slug = 'modern-classic'
ON CONFLICT DO NOTHING;

SELECT '✅ All presets imported successfully!' as result;
