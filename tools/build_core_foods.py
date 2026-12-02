"""
Build src/main/resources/catalog/core-foods.json from USDA FoodData Central
(SR Legacy, public domain).

Core foods are the plain ingredients people log or cook with (rice, eggs, dal,
oil, milk...). Values come straight from USDA, per 100 g; the household
portions below are ours. Dishes (src/main/resources/catalog/dishes.json) are
built from these at startup.

Usage:
  1. Download and unzip the SR Legacy CSV archive:
     https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
  2. python tools/build_core_foods.py <unzipped folder>
"""
import csv
import json
import os
import sys

# FoodData Central nutrient ids -> our field names.
NUTRIENTS = {
    1008: 'calories',
    1003: 'proteinG',
    1005: 'carbsG',
    1004: 'fatG',
    1079: 'fiberG',
    2000: 'sugarG',
    1093: 'sodiumMg',
    1057: 'caffeineMg',
}

KATORI_RICE = [('1 katori', 150), ('1 plate', 250), ('1 cup', 158)]
KATORI = [('1 katori', 150)]
TSP_OIL = [('1 tsp', 4.5), ('1 tbsp', 13.6)]
TSP_FAT = [('1 tsp', 5), ('1 tbsp', 14)]
GLASS = [('1 glass (250 ml)', 258), ('1 cup (200 ml)', 206), ('1 tbsp', 15)]
DRY_DAL = [('1 tbsp', 12), ('1/4 cup', 50)]

# code, display name, FDC id, aliases, portions [(label, grams)]
FOODS = [
    # Grains and staples
    ('rice-white-boiled', 'Rice, white, boiled', 169757,
     ['white rice', 'plain rice', 'steamed rice', 'cooked rice', 'boiled rice', 'chawal', 'bhat', 'basmati rice'], KATORI_RICE),
    ('rice-brown-boiled', 'Rice, brown, boiled', 169704, ['brown rice', 'cooked brown rice'], KATORI_RICE),
    ('rice-parboiled-boiled', 'Rice, parboiled (sela), boiled', 169759, ['sela rice', 'parboiled rice'], KATORI_RICE),
    ('rice-white-raw', 'Rice, white, raw (uncooked)', 169756, ['uncooked rice', 'dry rice'], [('1 tbsp', 12), ('1/4 cup', 46)]),
    ('roti', 'Roti / chapati, plain', 171844, ['chapati', 'chapatti', 'phulka', 'fulka'], [('1 roti', 40)]),
    ('paratha', 'Paratha, whole wheat, plain', 174076, ['parantha', 'plain paratha'], [('1 paratha', 80)]),
    ('naan', 'Naan, plain', 171845, ['nan'], [('1 naan', 90)]),
    ('atta', 'Wheat flour, whole (atta)', 168893, ['atta', 'whole wheat flour', 'gehu atta'], [('1 tbsp', 8), ('1 cup', 120)]),
    ('semolina', 'Semolina (suji / rava)', 168933, ['suji', 'sooji', 'rava', 'rawa'], [('1 tbsp', 10), ('1/4 cup', 42)]),
    ('oats', 'Oats, rolled (dry)', 169705, ['oatmeal', 'rolled oats', 'porridge oats'], [('1/2 cup', 40), ('1 tbsp', 5)]),
    ('bread-white', 'Bread, white', 174924, ['white bread', 'sandwich bread'], [('1 slice', 25)]),
    ('bread-brown', 'Bread, whole wheat (brown)', 172688, ['brown bread', 'whole wheat bread', 'atta bread'], [('1 slice', 28)]),
    ('pasta-boiled', 'Pasta, boiled', 169737, ['cooked pasta', 'macaroni', 'spaghetti'], [('1 cup', 140)]),
    ('potato-boiled', 'Potato, boiled', 170440, ['aloo', 'alu', 'boiled potato'], [('1 medium', 150)]),
    ('potato-raw', 'Potato, raw', 170026, ['aloo', 'alu'], [('1 medium', 170)]),
    ('sweet-potato', 'Sweet potato, baked', 168483, ['shakarkandi'], [('1 medium', 115)]),

    # Pulses and soya
    ('toor-dal-raw', 'Toor dal / arhar, raw', 172436, ['arhar dal', 'tuvar dal', 'red gram', 'pigeon peas'], DRY_DAL),
    ('toor-dal-boiled', 'Toor dal, boiled (plain)', 172437, ['arhar dal cooked', 'plain dal'], KATORI),
    ('masoor-dal-raw', 'Masoor dal (red lentils), raw', 174284, ['masoor', 'red lentils', 'lal masoor'], DRY_DAL),
    ('lentils-boiled', 'Lentils (masoor), boiled', 172421, ['masoor dal cooked', 'lentils'], KATORI),
    ('moong-raw', 'Moong (green gram), raw', 174256, ['moong dal', 'mung', 'green gram'], DRY_DAL),
    ('moong-boiled', 'Moong (green gram), boiled', 174257, ['moong dal cooked'], KATORI),
    ('moong-sprouts', 'Moong sprouts, raw', 169957, ['sprouts', 'mung sprouts', 'ankurit moong'], [('1 katori', 100)]),
    ('urad-raw', 'Urad (black gram), raw', 174259, ['urad dal', 'black gram', 'mungo beans'], DRY_DAL),
    ('chana-raw', 'Chickpeas / chana, raw', 173756, ['kabuli chana', 'chole', 'garbanzo', 'chick peas'], DRY_DAL),
    ('chana-boiled', 'Chickpeas / chana, boiled', 173757, ['boiled chana', 'kabuli chana boiled'], KATORI),
    ('rajma-raw', 'Rajma (kidney beans), raw', 173744, ['rajma', 'kidney beans', 'red kidney beans'], DRY_DAL),
    ('rajma-boiled', 'Rajma (kidney beans), boiled', 175194, ['boiled rajma'], KATORI),
    ('soya-chunks', 'Soya chunks, dry', 174275,
     ['soya', 'soy chunks', 'soya badi', 'soya bari', 'nutrela', 'meal maker', 'textured soy protein', 'soya granules'],
     [('1 katori cooked (from 30 g dry)', 30), ('1 handful dry', 25)]),
    ('tofu', 'Tofu, firm', 172475, ['bean curd', 'soy paneer'], [('1 block piece', 100)]),

    # Eggs
    ('egg-whole', 'Egg, whole, raw', 171287, ['egg', 'eggs', 'anda', 'raw egg'], [('1 egg', 50)]),
    ('egg-boiled', 'Egg, whole, boiled', 173424, ['boiled egg', 'hard boiled egg', 'ubla anda', 'anda'], [('1 egg', 50)]),
    ('egg-fried', 'Egg, fried', 173423, ['fried egg', 'sunny side up', 'half fry'], [('1 egg', 46)]),
    ('egg-white', 'Egg white, raw', 172183, ['egg whites', 'anda safedi'], [('1 egg white', 33)]),

    # Meat and fish
    ('chicken-breast-raw', 'Chicken breast, skinless, raw', 171077, ['chicken', 'chicken breast'], [('1 piece', 120)]),
    ('chicken-breast-grilled', 'Chicken breast, grilled', 171534, ['grilled chicken', 'chicken breast cooked'], [('1 piece', 100)]),
    ('chicken-thigh-raw', 'Chicken thigh, skinless, raw', 173627, ['chicken thigh', 'chicken leg'], [('1 thigh', 100)]),
    ('goat-raw', 'Mutton / goat meat, raw', 175303, ['mutton', 'goat', 'bakra'], [('1 katori pieces', 120)]),
    ('fish-tilapia', 'Fish, tilapia, raw', 175176, ['fish', 'tilapia'], [('1 fillet', 110)]),
    ('fish-salmon', 'Fish, salmon, raw', 175167, ['salmon'], [('1 fillet', 150)]),

    # Dairy
    ('milk-whole', 'Milk, whole (full cream)', 171265, ['milk', 'full cream milk', 'doodh'], GLASS),
    ('milk-toned', 'Milk, toned (2% fat)', 171267, ['toned milk', 'low fat milk', 'double toned milk'], GLASS),
    ('milk-skim', 'Milk, skimmed', 171269, ['skim milk', 'fat free milk'], GLASS),
    ('curd', 'Curd / dahi, whole milk', 171284, ['dahi', 'yogurt', 'yoghurt', 'plain curd'], [('1 katori', 150), ('1 tbsp', 15)]),
    ('curd-low-fat', 'Curd / dahi, low fat', 170886, ['low fat dahi', 'low fat yogurt'], [('1 katori', 150)]),
    ('ghee', 'Ghee', 171314, ['clarified butter', 'desi ghee'], TSP_FAT),
    ('butter', 'Butter, salted', 173410, ['makkhan', 'amul butter'], TSP_FAT),
    ('cheese-cheddar', 'Cheese, cheddar (slice)', 170899, ['cheese slice', 'cheese', 'processed cheese'], [('1 slice', 20)]),
    ('cheese-mozzarella', 'Cheese, mozzarella', 170845, ['mozzarella', 'pizza cheese'], [('1 tbsp grated', 7), ('1/4 cup grated', 28)]),
    ('cream', 'Cream, heavy (malai)', 170859, ['malai', 'fresh cream', 'heavy cream'], [('1 tbsp', 15)]),
    ('whey-isolate', 'Whey protein powder (isolate)', 173177, ['whey', 'protein powder', 'protein shake'], [('1 scoop', 30)]),

    # Fats and oils
    ('oil-sunflower', 'Oil, sunflower (refined)', 171025, ['oil', 'cooking oil', 'refined oil', 'sunflower oil'], TSP_OIL),
    ('oil-mustard', 'Oil, mustard', 172337, ['sarson oil', 'mustard oil'], TSP_OIL),
    ('oil-soybean', 'Oil, soybean', 171411, ['soybean oil', 'refined oil'], TSP_OIL),
    ('oil-olive', 'Oil, olive', 171413, ['olive oil'], TSP_OIL),
    ('oil-coconut', 'Oil, coconut', 171412, ['coconut oil'], TSP_OIL),

    # Vegetables
    ('onion', 'Onion, raw', 170000, ['pyaz', 'pyaaz', 'kanda'], [('1 medium', 110)]),
    ('tomato', 'Tomato, raw', 170457, ['tamatar'], [('1 medium', 120)]),
    ('spinach', 'Spinach (palak), raw', 168462, ['palak'], [('1 cup', 30)]),
    ('cucumber', 'Cucumber, raw', 168409, ['kheera', 'kakdi'], [('1 medium', 200)]),
    ('carrot', 'Carrot, raw', 170393, ['gajar'], [('1 medium', 60)]),
    ('cauliflower', 'Cauliflower (gobi), raw', 169986, ['gobi', 'phool gobi'], [('1 cup', 100)]),
    ('cabbage', 'Cabbage, raw', 169975, ['patta gobi', 'band gobi'], [('1 cup', 90)]),
    ('peas', 'Green peas (matar), raw', 170419, ['matar', 'mutter', 'peas'], [('1/4 cup', 36)]),
    ('okra', 'Okra (bhindi), raw', 169260, ['bhindi', 'ladies finger'], [('1 cup', 100)]),

    # Fruit
    ('banana', 'Banana', 173944, ['kela'], [('1 medium', 118)]),
    ('apple', 'Apple, with skin', 171688, ['seb'], [('1 medium', 180)]),
    ('mango', 'Mango', 169910, ['aam'], [('1 cup pieces', 165)]),
    ('orange', 'Orange', 169097, ['santra', 'narangi'], [('1 medium', 130)]),
    ('papaya', 'Papaya', 169926, ['papita'], [('1 cup pieces', 145)]),
    ('grapes', 'Grapes', 174683, ['angoor'], [('1 cup', 150)]),
    ('watermelon', 'Watermelon', 167765, ['tarbooz'], [('1 cup pieces', 152)]),
    ('guava', 'Guava', 173044, ['amrood'], [('1 fruit', 55)]),
    ('pomegranate', 'Pomegranate', 169134, ['anar'], [('1/2 cup seeds', 87)]),
    ('dates', 'Dates (khajur)', 168191, ['khajur', 'medjool'], [('1 date', 24)]),
    ('raisins', 'Raisins (kishmish)', 168165, ['kishmish'], [('1 tbsp', 9)]),

    # Nuts and seeds
    ('peanuts', 'Peanuts, raw', 172430, ['moongphali', 'groundnut', 'mungfali'], [('1 handful', 30)]),
    ('almonds', 'Almonds', 170567, ['badam'], [('10 almonds', 12)]),
    ('cashews', 'Cashews', 170162, ['kaju'], [('10 cashews', 15)]),
    ('walnuts', 'Walnuts', 170187, ['akhrot'], [('1 handful', 28)]),
    ('peanut-butter', 'Peanut butter, smooth', 172470, ['pb'], [('1 tbsp', 16)]),
    ('chia', 'Chia seeds', 170554, ['chia'], [('1 tbsp', 12)]),
    ('flaxseed', 'Flaxseed (alsi)', 169414, ['alsi', 'flax seeds', 'linseed'], [('1 tbsp', 10)]),

    # Sweeteners and drinks
    ('sugar', 'Sugar', 169655, ['cheeni', 'shakkar', 'white sugar'], [('1 tsp', 4.2), ('1 tbsp', 12.5)]),
    ('honey', 'Honey', 169640, ['shahad'], [('1 tsp', 7), ('1 tbsp', 21)]),
    ('tea-black', 'Tea, black, brewed (no milk)', 173227, ['black tea', 'chai patti'], [('1 cup', 240)]),
    ('coffee-black', 'Coffee, brewed (black)', 171890, ['black coffee', 'filter coffee decoction'], [('1 cup', 240)]),
    ('soymilk', 'Soy milk, unsweetened', 172446, ['soya milk'], [('1 glass (250 ml)', 255)]),
    ('almond-milk', 'Almond milk, unsweetened', 174832, ['badam milk unsweetened'], [('1 glass (250 ml)', 250)]),
]


def main(folder):
    names = {r['fdc_id']: r['description'] for r in csv.DictReader(open(os.path.join(folder, 'food.csv'), encoding='utf-8'))}
    wanted = {str(f[2]) for f in FOODS}
    values = {}
    with open(os.path.join(folder, 'food_nutrient.csv'), encoding='utf-8') as fh:
        for r in csv.DictReader(fh):
            if r['fdc_id'] in wanted and r['nutrient_id'].isdigit() and int(r['nutrient_id']) in NUTRIENTS:
                values.setdefault(r['fdc_id'], {})[NUTRIENTS[int(r['nutrient_id'])]] = round(float(r['amount']), 2)

    out = []
    for code, name, fdc, aliases, portions in FOODS:
        fid = str(fdc)
        if fid not in names:
            sys.exit(f'FDC id {fdc} ({code}) not found')
        per100 = values.get(fid, {})
        if 'calories' not in per100:
            sys.exit(f'{code}: no energy value in FDC {fdc}')
        out.append({
            'code': code,
            'name': name,
            'aliases': aliases,
            'fdcId': fdc,
            'usdaDescription': names[fid],
            'per100g': {k: per100.get(k) for k in NUTRIENTS.values()},
            'portions': [{'label': label, 'grams': grams} for label, grams in portions],
        })

    dest = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'catalog', 'core-foods.json')
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    with open(dest, 'w', encoding='utf-8', newline='\n') as fh:
        json.dump({
            'source': 'USDA FoodData Central, SR Legacy (April 2018), public domain. Portions by IRIS.',
            'foods': out,
        }, fh, indent=1, ensure_ascii=False)
        fh.write('\n')
    print(f'wrote {len(out)} foods to {os.path.normpath(dest)}')


if __name__ == '__main__':
    main(sys.argv[1])
