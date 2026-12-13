import express from 'express';
import rateLimit from 'express-rate-limit';

const GOOGLE_MAPS_BASE_URL = 'https://places.googleapis.com/v1';
const GOOGLE_ROUTES_URL = 'https://routes.googleapis.com/directions/v2:computeRoutes';
const GOOGLE_GEOCODE_URL = 'https://maps.googleapis.com/maps/api/geocode/json';

function getMapsServerApiKey(env = process.env) {
  const keys = [
    env.GOOGLE_MAPS_SERVER_API_KEY,
    env.MAPS_API_KEY,
    env.VITE_GOOGLE_MAPS_API_KEY,
  ];
  for (const k of keys) {
    const clean = String(k || '').trim();
    if (clean && clean !== 'UNSET' && clean !== 'MY_MAPS_API_KEY' && clean !== 'your_api_key_here') {
      return clean;
    }
  }
  return '';
}

export function createMapsRouter(options = {}) {
  const router = express.Router();
  const env = options.env || process.env;
  const fetchImpl = options.fetchImpl || globalThis.fetch;
  const verifyTokenFn = options.verifyFirebaseIdTokenFn;

  const mapsRateLimiter = rateLimit({
    windowMs: 60 * 1000,
    max: Number(options.mapsRateLimitMax) || 50,
    standardHeaders: true,
    legacyHeaders: false,
    handler: (_req, res) => {
      res.status(429).json({
        ok: false,
        code: 'MAPS_RATE_LIMITED',
        error: 'AM Maps rate limit exceeded (maximum 50 requests per minute). Please wait briefly.',
      });
    },
  });

  router.use(mapsRateLimiter);

  function extractAuthToken(req) {
    const headerToken = String(req.headers['x-firebase-id-token'] || req.headers['x-am-auth-token'] || '').trim();
    const authHeader = String(req.headers.authorization || '').trim();
    const bearer = authHeader.match(/^Bearer\s+(.+)$/i)?.[1]?.trim() || '';
    return headerToken || bearer;
  }

  router.get('/config', (req, res) => {
    const apiKey = getMapsServerApiKey(env);
    res.setHeader('Cache-Control', 'no-store');
    return res.status(200).json({
      ok: true,
      mapsConfigured: Boolean(apiKey),
      provider: 'google_maps_platform',
    });
  });

  router.post('/places/search', async (req, res) => {
    const apiKey = getMapsServerApiKey(env);
    if (!apiKey) {
      return res.status(503).json({
        ok: false,
        code: 'MAPS_API_KEY_MISSING',
        error: 'GOOGLE_MAPS_SERVER_API_KEY is not configured on the Express server.',
      });
    }

    const { query, latitude, longitude, radiusMeters = 10000, pageSize = 12 } = req.body || {};
    const cleanQuery = String(query || '').trim();
    if (!cleanQuery) {
      return res.status(400).json({ ok: false, code: 'INVALID_QUERY', error: 'Search query is required.' });
    }

    const payload = {
      textQuery: cleanQuery,
      pageSize: Number(pageSize) > 0 ? Math.min(Number(pageSize), 20) : 10,
    };

    if (typeof latitude === 'number' && typeof longitude === 'number' && !isNaN(latitude) && !isNaN(longitude)) {
      payload.locationBias = {
        circle: {
          center: { latitude, longitude },
          radius: Number(radiusMeters) || 10000,
        },
      };
    }

    try {
      const googleRes = await fetchImpl(`${GOOGLE_MAPS_BASE_URL}/places:searchText`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Goog-Api-Key': apiKey,
          'X-Goog-FieldMask': 'places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.googleMapsUri,places.primaryTypeDisplayName,places.currentOpeningHours.openNow',
        },
        body: JSON.stringify(payload),
      });

      const bodyText = await googleRes.text();
      if (!googleRes.ok) {
        return res.status(googleRes.status).json({
          ok: false,
          code: 'PLACES_API_ERROR',
          error: `Google Places API HTTP ${googleRes.status}`,
          details: bodyText.slice(0, 300),
        });
      }

      const data = JSON.parse(bodyText);
      return res.status(200).json({ ok: true, ...data });
    } catch (err) {
      return res.status(502).json({
        ok: false,
        code: 'PLACES_NETWORK_ERROR',
        error: err?.message || 'Unable to connect to Google Places API.',
      });
    }
  });

  router.post('/places/nearby', async (req, res) => {
    const apiKey = getMapsServerApiKey(env);
    if (!apiKey) {
      return res.status(503).json({
        ok: false,
        code: 'MAPS_API_KEY_MISSING',
        error: 'GOOGLE_MAPS_SERVER_API_KEY is not configured on the Express server.',
      });
    }

    const { latitude, longitude, includedTypes = ['restaurant', 'cafe', 'hospital', 'transit_station'], radiusMeters = 5000, maxResultCount = 12 } = req.body || {};
    if (typeof latitude !== 'number' || typeof longitude !== 'number' || isNaN(latitude) || isNaN(longitude)) {
      return res.status(400).json({ ok: false, code: 'INVALID_COORDINATES', error: 'Valid latitude and longitude are required.' });
    }

    const payload = {
      includedTypes: Array.isArray(includedTypes) && includedTypes.length > 0 ? includedTypes : ['restaurant', 'cafe', 'hospital'],
      maxResultCount: Number(maxResultCount) > 0 ? Math.min(Number(maxResultCount), 20) : 10,
      locationRestriction: {
        circle: {
          center: { latitude, longitude },
          radius: Number(radiusMeters) || 5000,
        },
      },
    };

    try {
      const googleRes = await fetchImpl(`${GOOGLE_MAPS_BASE_URL}/places:searchNearby`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Goog-Api-Key': apiKey,
          'X-Goog-FieldMask': 'places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.googleMapsUri,places.primaryTypeDisplayName,places.currentOpeningHours.openNow',
        },
        body: JSON.stringify(payload),
      });

      const bodyText = await googleRes.text();
      if (!googleRes.ok) {
        return res.status(googleRes.status).json({
          ok: false,
          code: 'NEARBY_API_ERROR',
          error: `Google Nearby Places HTTP ${googleRes.status}`,
          details: bodyText.slice(0, 300),
        });
      }

      const data = JSON.parse(bodyText);
      return res.status(200).json({ ok: true, ...data });
    } catch (err) {
      return res.status(502).json({
        ok: false,
        code: 'NEARBY_NETWORK_ERROR',
        error: err?.message || 'Unable to connect to Google Nearby Places API.',
      });
    }
  });

  router.post('/routes', async (req, res) => {
    const apiKey = getMapsServerApiKey(env);
    if (!apiKey) {
      return res.status(503).json({
        ok: false,
        code: 'MAPS_API_KEY_MISSING',
        error: 'GOOGLE_MAPS_SERVER_API_KEY is not configured on the Express server.',
      });
    }

    const { origin, destination, travelMode = 'DRIVE', routingPreference = 'TRAFFIC_AWARE', computeAlternativeRoutes = true } = req.body || {};
    if (!origin || !destination) {
      return res.status(400).json({ ok: false, code: 'INVALID_ROUTE_PARAMS', error: 'Origin and destination are required.' });
    }

    const formatWaypoint = (wp) => {
      if (typeof wp === 'string' && wp.includes(',')) {
        const [lat, lng] = wp.split(',').map(s => Number(s.trim()));
        if (!isNaN(lat) && !isNaN(lng)) {
          return { location: { latLng: { latitude: lat, longitude: lng } } };
        }
        return { address: wp };
      }
      if (wp && typeof wp === 'object' && typeof wp.latitude === 'number' && typeof wp.longitude === 'number') {
        return { location: { latLng: { latitude: wp.latitude, longitude: wp.longitude } } };
      }
      return { address: String(wp) };
    };

    const payload = {
      origin: formatWaypoint(origin),
      destination: formatWaypoint(destination),
      travelMode: String(travelMode || 'DRIVE').toUpperCase(),
      routingPreference: String(routingPreference || 'TRAFFIC_AWARE').toUpperCase(),
      computeAlternativeRoutes: Boolean(computeAlternativeRoutes),
      languageCode: 'en-US',
      units: 'METRIC',
    };

    try {
      const googleRes = await fetchImpl(GOOGLE_ROUTES_URL, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Goog-Api-Key': apiKey,
          'X-Goog-FieldMask': 'routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline,routes.legs',
        },
        body: JSON.stringify(payload),
      });

      const bodyText = await googleRes.text();
      if (!googleRes.ok) {
        return res.status(googleRes.status).json({
          ok: false,
          code: 'ROUTES_API_ERROR',
          error: `Google Routes API HTTP ${googleRes.status}`,
          details: bodyText.slice(0, 300),
        });
      }

      const data = JSON.parse(bodyText);
      return res.status(200).json({ ok: true, ...data });
    } catch (err) {
      return res.status(502).json({
        ok: false,
        code: 'ROUTES_NETWORK_ERROR',
        error: err?.message || 'Unable to connect to Google Routes API.',
      });
    }
  });

  router.post('/geocode', async (req, res) => {
    const apiKey = getMapsServerApiKey(env);
    if (!apiKey) {
      return res.status(503).json({
        ok: false,
        code: 'MAPS_API_KEY_MISSING',
        error: 'GOOGLE_MAPS_SERVER_API_KEY is not configured on the Express server.',
      });
    }

    const { address, lat, lng } = req.body || {};
    const queryStr = address ? `address=${encodeURIComponent(String(address).trim())}` : (typeof lat === 'number' && typeof lng === 'number' ? `latlng=${lat},${lng}` : '');
    if (!queryStr) {
      return res.status(400).json({ ok: false, code: 'INVALID_GEOCODE_QUERY', error: 'Address or coordinates are required for geocoding.' });
    }

    try {
      const googleRes = await fetchImpl(`${GOOGLE_GEOCODE_URL}?${queryStr}&key=${apiKey}`);
      const bodyText = await googleRes.text();
      if (!googleRes.ok) {
        return res.status(googleRes.status).json({
          ok: false,
          code: 'GEOCODE_API_ERROR',
          error: `Google Geocoding HTTP ${googleRes.status}`,
        });
      }
      const data = JSON.parse(bodyText);
      return res.status(200).json({ ok: true, ...data });
    } catch (err) {
      return res.status(502).json({
        ok: false,
        code: 'GEOCODE_NETWORK_ERROR',
        error: err?.message || 'Unable to connect to Google Geocoding API.',
      });
    }
  });

  return router;
}
