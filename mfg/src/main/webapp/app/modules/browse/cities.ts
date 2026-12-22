export const CITIES = [
  { key: 'RIYADH', nameEn: 'Riyadh', nameAr: 'الرياض', latitude: 24.7136, longitude: 46.6753, region: 'Riyadh' },
  { key: 'JEDDAH', nameEn: 'Jeddah', nameAr: 'جدة', latitude: 21.4858, longitude: 39.1925, region: 'Makkah' },
  { key: 'MECCA', nameEn: 'Mecca', nameAr: 'مكة', latitude: 21.3891, longitude: 39.8579, region: 'Makkah' },
  { key: 'MEDINA', nameEn: 'Medina', nameAr: 'المدينة', latitude: 24.4672, longitude: 39.6111, region: 'Madinah' },
  { key: 'TAIF', nameEn: 'Taif', nameAr: 'الطائف', latitude: 21.2703, longitude: 40.4158, region: 'Makkah' },
  { key: 'DAMMAM', nameEn: 'Dammam', nameAr: 'الدمام', latitude: 26.4207, longitude: 50.0888, region: 'Eastern Province' },
  { key: 'KHOBAR', nameEn: 'Khobar', nameAr: 'الخبر', latitude: 26.2172, longitude: 50.1971, region: 'Eastern Province' },
  { key: 'DHAHRAN', nameEn: 'Dhahran', nameAr: 'الظهران', latitude: 26.2362, longitude: 50.1544, region: 'Eastern Province' },
  { key: 'AL_AHSA', nameEn: 'Al Ahsa', nameAr: 'الأحساء', latitude: 25.3637, longitude: 49.5877, region: 'Eastern Province' },
  { key: 'JUBAIL', nameEn: 'Jubail', nameAr: 'الجبيل', latitude: 27.0046, longitude: 49.646, region: 'Eastern Province' },
  { key: 'QATIF', nameEn: 'Qatif', nameAr: 'القطيف', latitude: 26.5196, longitude: 50.0115, region: 'Eastern Province' },
  { key: 'YANBU', nameEn: 'Yanbu', nameAr: 'ينبع', latitude: 24.0895, longitude: 38.0618, region: 'Madinah' },
  { key: 'ALULA', nameEn: 'AlUla', nameAr: 'العلا', latitude: 26.6085, longitude: 37.9238, region: 'Madinah' },
  { key: 'TABUK', nameEn: 'Tabuk', nameAr: 'تبوك', latitude: 28.3835, longitude: 36.5662, region: 'Tabuk' },
  { key: 'BURAYDAH', nameEn: 'Buraydah', nameAr: 'بريدة', latitude: 26.326, longitude: 43.975, region: 'Qassim' },
  { key: 'HAIL', nameEn: 'Hail', nameAr: 'حائل', latitude: 27.5219, longitude: 41.6907, region: "Ha'il" },
  { key: 'ABHA', nameEn: 'Abha', nameAr: 'أبها', latitude: 18.2164, longitude: 42.5053, region: 'Asir' },
  {
    key: 'KHAMIS_MUSHAIT',
    nameEn: 'Khamis Mushait',
    nameAr: 'خميس مشيط',
    latitude: 18.3061,
    longitude: 42.7333,
    region: 'Asir',
  },
  { key: 'JAZAN', nameEn: 'Jazan', nameAr: 'جازان', latitude: 16.8892, longitude: 42.5511, region: 'Jazan' },
  { key: 'NAJRAN', nameEn: 'Najran', nameAr: 'نجران', latitude: 17.4917, longitude: 44.1322, region: 'Najran' },
  { key: 'AL_BAHAH', nameEn: 'Al Bahah', nameAr: 'الباحة', latitude: 20.0129, longitude: 41.4677, region: 'Al Bahah' },
  { key: 'SAKAKA', nameEn: 'Sakaka', nameAr: 'سكاكا', latitude: 29.9697, longitude: 40.2064, region: 'Al Jawf' },
  { key: 'ARAR', nameEn: 'Arar', nameAr: 'عرعر', latitude: 30.9754, longitude: 41.0381, region: 'Northern Borders' },
] as const;

export type CityKey = (typeof CITIES)[number]['key'];

export interface CityEntry {
  key: CityKey;
  nameEn: string;
  nameAr: string;
  latitude: number;
  longitude: number;
  region: string;
  labelKey: string;
}

export const cityLabelKey = (city: CityKey): string => `mfgBrowse.city.${city.toLowerCase()}`;

export const CITY_REGISTRY: readonly CityEntry[] = Object.freeze(
  CITIES.map((city): CityEntry => ({ ...city, labelKey: cityLabelKey(city.key) })),
);

const CITY_KEYS: ReadonlySet<string> = new Set(CITIES.map(city => city.key));

export const isCityKey = (value: string): value is CityKey => CITY_KEYS.has(value);

const CITY_BY_NAME_EN: ReadonlyMap<string, CityEntry> = new Map(CITY_REGISTRY.map(city => [city.nameEn.trim().toLowerCase(), city]));

export const cityLabelKeyByNameEn = (nameEn?: string | null): string | undefined => {
  const normalized = nameEn?.trim().toLowerCase();
  return normalized ? CITY_BY_NAME_EN.get(normalized)?.labelKey : undefined;
};
