import { getOfficialHighCourtAdvocates } from '@/data/officialStateAdvocates';
import api from './api';

export const DISTRICT_PAGE_SIZE = 9;

function localPage(rows, page) {
  const start = (page - 1) * DISTRICT_PAGE_SIZE;
  return {
    advocates: rows.slice(start, start + DISTRICT_PAGE_SIZE),
    total: rows.length,
    totalPages: Math.ceil(rows.length / DISTRICT_PAGE_SIZE),
    localRows: rows,
  };
}

function canUseLocalDirectory(error, signal) {
  return !signal.aborted && error.raw?.isAxiosError &&
    (!error.status || error.status === 404 || error.status >= 500);
}

export async function getDistrictCategories(state, district, signal) {
  try {
    const categories = await api.get('/lawyers/categories', {
      params: { state, district }, signal, timeout: 5000,
    });
    if (categories?.length) return categories;
  } catch (error) {
    if (!canUseLocalDirectory(error, signal)) throw error;
  }

  const rows = await getOfficialHighCourtAdvocates(state, district);
  return [...new Set((rows ?? []).map(row => row.specialization?.trim()).filter(Boolean))].sort();
}

function filterCategory(rows, category) {
  if (!category) return rows;
  return rows.filter(row => row.specialization?.trim().toLowerCase() === category.toLowerCase());
}

// Keep the same data source as the user moves through a district's results.
export async function searchRealDistrictAdvocates(state, district, page, localRows, signal, category = '') {
  if (localRows) return localPage(localRows, page);
  try {
    const data = await api.get('/lawyers/search', {
      params: { state, district, page, category: category || undefined },
      signal,
      timeout: 5000,
    });
    // Older servers return all matches as an array.
    if (Array.isArray(data) && data.length) return localPage(filterCategory(data, category), page);
    if (data.total > 0 || page > 1) {
      // Older paginated servers may ignore the category parameter.
      if (category && filterCategory(data.advocates, category).length !== data.advocates.length) {
        throw new Error('Category search requires the updated directory service.');
      }
      return data;
    }
  } catch (err) {
    if (page > 1 || !canUseLocalDirectory(err, signal)) throw err;
  }

  const roll = await getOfficialHighCourtAdvocates(state, district);
  // Map listings have no verified specialization and cannot satisfy a category filter.
  if (category || roll?.length) return localPage(filterCategory(roll ?? [], category), page);
  if (signal.aborted) throw signal.reason;
  return localPage(await searchMap(state, district), page);
}

async function searchMap(cleanState, cleanDistrict) {
  try {
    const osmUrl = `https://nominatim.openstreetmap.org/search?q=${encodeURIComponent(
      `Lawyers Advocates in ${cleanDistrict} ${cleanState} India`
    )}&format=json&addressdetails=1&limit=40`;

    const response = await fetch(osmUrl, { signal: AbortSignal.timeout(5000) });
    if (!response.ok) return [];
    const places = await response.json();
    if (!Array.isArray(places)) return [];
    return places.map((place, index) => ({
      id: 'osm-' + (place.place_id ?? index),
      name: place.display_name.split(',')[0],
      address: place.display_name,
      district: cleanDistrict,
      state: cleanState,
      source: 'OpenStreetMap',
    }));
  } catch {
    return [];
  }
}
