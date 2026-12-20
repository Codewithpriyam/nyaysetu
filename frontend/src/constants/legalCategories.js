import guides from '@/data/legalGuides.json';

export const CATEGORY_SETS = guides;
export const ALL_CATEGORIES = CATEGORY_SETS.flatMap((set) => set.categories);
export const LEGAL_CATEGORIES = ALL_CATEGORIES;

export const getCategoryBySlug = (slug) =>
  ALL_CATEGORIES.find((c) => c.slug === slug || c.id === slug);
