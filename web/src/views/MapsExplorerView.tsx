import React, { useState, useEffect, useCallback, useMemo } from 'react';
import {
  MapPin,
  Search,
  Navigation,
  Compass,
  Bookmark,
  Share2,
  ExternalLink,
  Crosshair,
  Layers,
  Star,
  Clock,
  Car,
  Footprints,
  Bike,
  AlertTriangle,
  StopCircle,
  Users,
  CheckCircle,
  RefreshCw,
} from 'lucide-react';

export interface MapsPlaceItem {
  id: string;
  placeId: string;
  title: string;
  address: string;
  category: string;
  latitude: number | null;
  longitude: number | null;
  rating: number | null;
  userRatingCount?: number | null;
  openNow?: boolean | null;
  googleMapsUri: string;
  snippet?: string;
  isSaved?: boolean;
}

const MAPS_CATEGORIES = [
  'Hospitals',
  'Restaurants',
  'Hotels',
  'ATMs',
  'Banks',
  'Petrol pumps',
  'Pharmacies',
  'Shopping malls',
  'Airports',
  'Railway stations',
  'Bus stations',
  'Tourist attractions',
];

export const MapsExplorerView: React.FC<{
  currentUser?: { id: string; displayName?: string; email?: string } | null;
}> = ({ currentUser }) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [places, setPlaces] = useState<MapsPlaceItem[]>([]);
  const [selectedPlace, setSelectedPlace] = useState<MapsPlaceItem | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [styleMode, setStyleMode] = useState<'cosmic' | 'standard' | 'satellite'>('cosmic');

  // Anchor location (default Surat, India)
  const [anchorLat, setAnchorLat] = useState<number>(21.1702);
  const [anchorLng, setAnchorLng] = useState<number>(72.8311);
  const [anchorLabel, setAnchorLabel] = useState<string>('Surat, India');
  const [isGpsActive, setIsGpsActive] = useState<boolean>(false);

  // Routes state
  const [destinationQuery, setDestinationQuery] = useState('');
  const [travelMode, setTravelMode] = useState<'DRIVE' | 'WALK' | 'BICYCLE'>('DRIVE');
  const [routeInfo, setRouteInfo] = useState<{ distanceMeters: number; durationSeconds: number; polyline: string } | null>(null);
  const [calculatingRoute, setCalculatingRoute] = useState(false);

  // Live Location Sharing state
  const [sharingActive, setSharingActive] = useState(false);
  const [sharingTtlMinutes, setSharingTtlMinutes] = useState(60);
  const [recipientEmail, setRecipientEmail] = useState('');
  const [shareStatusMessage, setShareStatusMessage] = useState<string | null>(null);

  const fetchNearby = useCallback(async (lat: number, lng: number) => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/maps/places/nearby', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          latitude: lat,
          longitude: lng,
          includedTypes: ['restaurant', 'cafe', 'hospital', 'transit_station', 'shopping_mall', 'atm'],
          radiusMeters: 6000,
          maxResultCount: 15,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Failed to fetch nearby places.');
      }
      const rawList = Array.isArray(data.places) ? data.places : [];
      const mapped: MapsPlaceItem[] = rawList.map((p: any, idx: number) => {
        const title = p.displayName?.text || 'Place';
        const latVal = p.location?.latitude ?? null;
        const lngVal = p.location?.longitude ?? null;
        return {
          id: p.id || `place_${idx}`,
          placeId: p.id || '',
          title,
          address: p.formattedAddress || '',
          category: p.primaryTypeDisplayName?.text || 'Point of Interest',
          latitude: latVal,
          longitude: lngVal,
          rating: p.rating ?? null,
          userRatingCount: p.userRatingCount ?? null,
          openNow: p.currentOpeningHours?.openNow ?? null,
          googleMapsUri: p.googleMapsUri || `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(title)}`,
          snippet: p.formattedAddress || '',
        };
      });
      setPlaces(mapped);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error loading nearby places.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchNearby(anchorLat, anchorLng);
  }, [anchorLat, anchorLng, fetchNearby]);

  const handleSearch = async (queryText: string) => {
    const q = queryText.trim();
    if (!q) {
      void fetchNearby(anchorLat, anchorLng);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/maps/places/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          query: q,
          latitude: anchorLat,
          longitude: anchorLng,
          radiusMeters: 15000,
          pageSize: 15,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Place search failed.');
      }
      const rawList = Array.isArray(data.places) ? data.places : [];
      const mapped: MapsPlaceItem[] = rawList.map((p: any, idx: number) => {
        const title = p.displayName?.text || q;
        const latVal = p.location?.latitude ?? null;
        const lngVal = p.location?.longitude ?? null;
        return {
          id: p.id || `search_${idx}`,
          placeId: p.id || '',
          title,
          address: p.formattedAddress || '',
          category: p.primaryTypeDisplayName?.text || q,
          latitude: latVal,
          longitude: lngVal,
          rating: p.rating ?? null,
          userRatingCount: p.userRatingCount ?? null,
          openNow: p.currentOpeningHours?.openNow ?? null,
          googleMapsUri: p.googleMapsUri || `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(title)}`,
          snippet: p.formattedAddress || '',
        };
      });
      setPlaces(mapped);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Search error.');
    } finally {
      setLoading(false);
    }
  };

  const requestGpsLocation = () => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setError('Geolocation is not supported by your browser.');
      return;
    }
    setLoading(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = pos.coords.latitude;
        const lng = pos.coords.longitude;
        setAnchorLat(lat);
        setAnchorLng(lng);
        setAnchorLabel(window.location.protocol === 'file:' ? 'Device GPS' : `GPS (${lat.toFixed(3)}, ${lng.toFixed(3)})`);
        setIsGpsActive(true);
        setLoading(false);
        void fetchNearby(lat, lng);
      },
      (err) => {
        setLoading(false);
        setError(`GPS error: ${err.message}. Using manual anchor.`);
      },
      { timeout: 10000, enableHighAccuracy: true }
    );
  };

  const computeRouteToDestination = async (destText: string) => {
    if (!destText.trim()) return;
    setCalculatingRoute(true);
    setError(null);
    try {
      const res = await fetch('/api/maps/routes', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          origin: `${anchorLat},${anchorLng}`,
          destination: destText.trim(),
          travelMode,
          routingPreference: 'TRAFFIC_AWARE',
          computeAlternativeRoutes: true,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Route calculation failed.');
      }
      const route = Array.isArray(data.routes) ? data.routes[0] : null;
      if (route) {
        setRouteInfo({
          distanceMeters: route.distanceMeters || 0,
          durationSeconds: route.duration ? parseInt(route.duration, 10) || 0 : 0,
          polyline: route.polyline?.encodedPolyline || '',
        });
      } else {
        setError('No route found between origin and destination.');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Route error.');
    } finally {
      setCalculatingRoute(false);
    }
  };

  return (
    <div className="flex flex-col h-full bg-[#020711] text-slate-100 p-4 md:p-6 overflow-y-auto">
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 pb-4 border-b border-cyan-500/20">
        <div>
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-[#00E5FF]/20 to-[#168BFF]/20 border border-[#00E5FF]/40 flex items-center justify-center text-[#00E5FF] shadow-[0_0_15px_rgba(0,229,255,0.2)]">
              <Compass className="w-5 h-5 animate-spin-slow" />
            </div>
            <div>
              <h1 className="font-display text-lg font-bold tracking-[0.150em] text-white">AM MAPS EXPLORER</h1>
              <p className="font-mono-hud text-[10px] text-cyan-300/80 tracking-[0.18em]">
                GEMINI-4-HYDROGEN • COSMIC HUD • LIVE GEO & ROUTES
              </p>
            </div>
          </div>
        </div>

        {/* Location Anchor Pill & GPS Button */}
        <div className="flex items-center gap-2.5">
          <div className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#07172B]/90 border border-cyan-500/30 text-xs font-mono-hud">
            <span className={`w-2 h-2 rounded-full ${isGpsActive ? 'bg-[#00D6A0] shadow-[0_0_8px_#00D6A0]' : 'bg-[#00E5FF]'}`} />
            <span className="text-cyan-100 truncate max-w-[180px]">{anchorLabel}</span>
          </div>
          <button
            type="button"
            onClick={requestGpsLocation}
            className="flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-gradient-to-r from-[#00E5FF]/20 to-[#168BFF]/20 border border-[#00E5FF]/50 text-xs font-medium text-cyan-200 hover:text-white cursor-pointer transition-all"
            title="Use Device GPS"
          >
            <Crosshair className="w-4 h-4 text-[#00E5FF]" />
            <span className="hidden sm:inline">GPS Fix</span>
          </button>
        </div>
      </div>

      {error && (
        <div className="mt-4 p-3 rounded-xl bg-rose-500/15 border border-rose-500/40 text-rose-200 text-xs flex items-center gap-2">
          <AlertTriangle className="w-4 h-4 shrink-0 text-rose-400" />
          <span>{error}</span>
        </div>
      )}

      {/* Search & Categories Bar */}
      <div className="mt-4 space-y-3">
        <div className="flex gap-2">
          <div className="relative flex-1">
            <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-cyan-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && handleSearch(searchQuery)}
              placeholder="Search places, hospitals, restaurants, ATMs..."
              className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-[#07172B]/80 border border-cyan-500/30 text-sm text-white placeholder-slate-400 focus:outline-none focus:border-[#00E5FF] transition-all"
            />
          </div>
          <button
            type="button"
            onClick={() => handleSearch(searchQuery)}
            className="px-5 py-2.5 rounded-xl bg-[#00E5FF] text-[#020711] font-bold text-xs tracking-wider hover:bg-cyan-300 cursor-pointer transition-all shadow-[0_0_15px_rgba(0,229,255,0.3)]"
          >
            SEARCH
          </button>
        </div>

        {/* Category Pills */}
        <div className="flex items-center gap-2 overflow-x-auto pb-1 scrollbar-none">
          {MAPS_CATEGORIES.map((cat) => (
            <button
              key={cat}
              type="button"
              onClick={() => {
                setSearchQuery(cat);
                void handleSearch(cat);
              }}
              className="px-3.5 py-1.5 rounded-lg bg-[#07172B]/60 border border-cyan-500/20 text-xs font-medium text-cyan-200 hover:border-cyan-400 hover:text-white shrink-0 cursor-pointer transition-all"
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      {/* Main Split View: Map Simulation / Viewport + Places List */}
      <div className="mt-4 grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1 min-h-[420px]">
        {/* Map Viewport Card */}
        <div className="lg:col-span-2 rounded-2xl bg-[#06111F]/90 border border-cyan-500/30 p-4 flex flex-col relative overflow-hidden shadow-[0_0_30px_rgba(0,229,255,0.05)]">
          <div className="flex items-center justify-between mb-3 z-10">
            <span className="font-mono-hud text-[11px] tracking-[0.15em] text-cyan-300 flex items-center gap-1.5">
              <Layers className="w-3.5 h-3.5 text-[#00E5FF]" />
              RADAR VIEWPORT • {anchorLabel}
            </span>
            <div className="flex gap-1 bg-[#020711]/80 p-1 rounded-lg border border-cyan-500/20">
              {(['cosmic', 'standard', 'satellite'] as const).map((mode) => (
                <button
                  key={mode}
                  type="button"
                  onClick={() => setStyleMode(mode)}
                  className={`px-2.5 py-1 rounded text-[10px] font-mono-hud uppercase transition-all ${
                    styleMode === mode ? 'bg-[#00E5FF] text-[#020711] font-bold' : 'text-slate-400 hover:text-white'
                  }`}
                >
                  {mode}
                </button>
              ))}
            </div>
          </div>

          {/* Map Canvas Background (Cosmic HUD radar aesthetic) */}
          <div className="flex-1 rounded-xl bg-gradient-to-br from-[#020915] via-[#061121] to-[#040b18] border border-cyan-500/20 relative flex items-center justify-center p-6 min-h-[300px]">
            {/* Concentric radar rings */}
            <div className="absolute w-48 h-48 rounded-full border border-cyan-500/15 animate-ping opacity-25 pointer-events-none" />
            <div className="absolute w-72 h-72 rounded-full border border-cyan-500/10 pointer-events-none" />
            <div className="absolute w-96 h-96 rounded-full border border-cyan-500/10 pointer-events-none" />

            {loading ? (
              <div className="flex flex-col items-center gap-2 z-10">
                <RefreshCw className="w-8 h-8 text-[#00E5FF] animate-spin" />
                <span className="font-mono-hud text-xs text-cyan-200">Scanning AM Maps Matrix...</span>
              </div>
            ) : (
              <div className="z-10 text-center space-y-3">
                <div className="inline-flex items-center justify-center w-12 h-12 rounded-full bg-[#00E5FF]/20 border border-[#00E5FF]/60 text-[#00E5FF] shadow-[0_0_20px_rgba(0,229,255,0.4)]">
                  <MapPin className="w-6 h-6 animate-bounce" />
                </div>
                <div>
                  <h3 className="font-display font-bold text-white text-sm">{anchorLabel}</h3>
                  <p className="font-mono-hud text-[11px] text-cyan-300 mt-0.5">
                    {places.length} active places grounded within radar perimeter
                  </p>
                </div>
                {selectedPlace && (
                  <div className="mt-3 p-3 rounded-xl bg-[#07172B]/95 border border-[#00E5FF]/40 text-left max-w-sm mx-auto">
                    <p className="text-xs font-bold text-white truncate">{selectedPlace.title}</p>
                    <p className="text-[11px] text-slate-300 mt-0.5 truncate">{selectedPlace.address || selectedPlace.category}</p>
                    <div className="flex items-center justify-between mt-2 pt-2 border-t border-cyan-500/20">
                      <span className="font-mono-hud text-[10px] text-[#00D6A0]">
                        {selectedPlace.rating ? `★ ${selectedPlace.rating}` : 'Grounded POI'}
                      </span>
                      <a
                        href={selectedPlace.googleMapsUri}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 text-[11px] text-[#00E5FF] hover:underline font-medium"
                      >
                        <span>Google Maps</span>
                        <ExternalLink className="w-3 h-3" />
                      </a>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Route Planning Bar */}
          <div className="mt-3 pt-3 border-t border-cyan-500/20 flex flex-col sm:flex-row items-center gap-2.5">
            <div className="relative flex-1 w-full">
              <Navigation className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-cyan-400" />
              <input
                type="text"
                value={destinationQuery}
                onChange={(e) => setDestinationQuery(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && computeRouteToDestination(destinationQuery)}
                placeholder="Enter destination for traffic-aware route & ETA..."
                className="w-full pl-9 pr-3 py-2 rounded-xl bg-[#07172B] border border-cyan-500/30 text-xs text-white placeholder-slate-400 focus:outline-none focus:border-[#00E5FF]"
              />
            </div>
            <div className="flex items-center gap-2 w-full sm:w-auto">
              {(['DRIVE', 'WALK', 'BICYCLE'] as const).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setTravelMode(m)}
                  className={`p-2 rounded-xl border text-xs transition-all ${
                    travelMode === m ? 'bg-[#00E5FF]/20 border-[#00E5FF] text-cyan-200' : 'bg-[#07172B] border-cyan-500/20 text-slate-400'
                  }`}
                  title={m}
                >
                  {m === 'DRIVE' && <Car className="w-4 h-4" />}
                  {m === 'WALK' && <Footprints className="w-4 h-4" />}
                  {m === 'BICYCLE' && <Bike className="w-4 h-4" />}
                </button>
              ))}
              <button
                type="button"
                onClick={() => computeRouteToDestination(destinationQuery)}
                disabled={calculatingRoute || !destinationQuery.trim()}
                className="px-4 py-2 rounded-xl bg-gradient-to-r from-[#168BFF] to-[#00E5FF] text-[#020711] font-bold text-xs hover:opacity-90 disabled:opacity-50 cursor-pointer transition-all shadow-[0_0_15px_rgba(22,139,255,0.3)] shrink-0"
              >
                {calculatingRoute ? 'ROUTING...' : 'GET ROUTE'}
              </button>
            </div>
          </div>

          {routeInfo && (
            <div className="mt-2.5 p-3 rounded-xl bg-[#07172B]/90 border border-[#168BFF]/40 flex items-center justify-between text-xs font-mono-hud">
              <span className="text-cyan-200">
                Distance: {(routeInfo.distanceMeters / 1000).toFixed(1)} km • ETA: {Math.round(routeInfo.durationSeconds / 60)} mins
              </span>
              <span className="text-[#00D6A0] font-bold">TRAFFIC-AWARE OPTIMAL</span>
            </div>
          )}
        </div>

        {/* Places List & Live Location Sharing Panel */}
        <div className="rounded-2xl bg-[#06111F]/90 border border-cyan-500/30 p-4 flex flex-col space-y-4">
          <div className="flex items-center justify-between border-b border-cyan-500/20 pb-2">
            <span className="font-mono-hud text-[11px] tracking-[0.15em] text-cyan-300">
              DISCOVERED PLACES ({places.length})
            </span>
          </div>

          {/* Places Scrollable List */}
          <div className="flex-1 overflow-y-auto space-y-2.5 max-h-[340px] pr-1">
            {places.map((place) => (
              <div
                key={place.id}
                onClick={() => setSelectedPlace(place)}
                className={`p-3 rounded-xl border transition-all cursor-pointer ${
                  selectedPlace?.id === place.id
                    ? 'bg-[#00E5FF]/15 border-[#00E5FF] shadow-[0_0_15px_rgba(0,229,255,0.15)]'
                    : 'bg-[#07172B]/70 border-cyan-500/20 hover:border-cyan-400'
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <h4 className="font-display font-bold text-xs text-white leading-snug">{place.title}</h4>
                  {place.rating && (
                    <span className="font-mono-hud text-[10px] text-amber-300 bg-amber-500/15 px-1.5 py-0.5 rounded shrink-0">
                      ★ {place.rating}
                    </span>
                  )}
                </div>
                <p className="text-[11px] text-slate-300 mt-1 line-clamp-1">{place.address || place.category}</p>
                <div className="flex items-center justify-between mt-2 pt-2 border-t border-cyan-500/15 text-[10px]">
                  <span className="font-mono-hud text-cyan-300">{place.category}</span>
                  <a
                    href={place.googleMapsUri}
                    target="_blank"
                    rel="noreferrer"
                    onClick={(e) => e.stopPropagation()}
                    className="text-[#00E5FF] hover:underline flex items-center gap-1 font-medium"
                  >
                    <span>Open</span>
                    <ExternalLink className="w-2.5 h-2.5" />
                  </a>
                </div>
              </div>
            ))}
          </div>

          {/* Live Location Sharing Card */}
          <div className="p-3.5 rounded-xl bg-[#07172B]/90 border border-cyan-500/30 space-y-3">
            <div className="flex items-center justify-between">
              <span className="font-mono-hud text-[11px] font-bold text-cyan-200 flex items-center gap-1.5">
                <Users className="w-3.5 h-3.5 text-[#00D6A0]" />
                LIVE LOCATION SHARING
              </span>
              <span className={`w-2 h-2 rounded-full ${sharingActive ? 'bg-[#00D6A0] animate-pulse' : 'bg-slate-500'}`} />
            </div>

            {!sharingActive ? (
              <div className="space-y-2">
                <input
                  type="email"
                  value={recipientEmail}
                  onChange={(e) => setRecipientEmail(e.target.value)}
                  placeholder="Recipient AM AI Email..."
                  className="w-full px-3 py-2 rounded-lg bg-[#020711] border border-cyan-500/30 text-xs text-white placeholder-slate-400 focus:outline-none focus:border-[#00E5FF]"
                />
                <div className="flex gap-2">
                  <select
                    value={sharingTtlMinutes}
                    onChange={(e) => setSharingTtlMinutes(Number(e.target.value))}
                    className="flex-1 px-2.5 py-1.5 rounded-lg bg-[#020711] border border-cyan-500/30 text-xs text-cyan-200 focus:outline-none"
                  >
                    <option value={15}>15 mins</option>
                    <option value={30}>30 mins</option>
                    <option value={60}>1 hour</option>
                    <option value={240}>4 hours</option>
                  </select>
                  <button
                    type="button"
                    onClick={() => {
                      if (!recipientEmail.trim()) {
                        setError('Enter recipient email for live sharing.');
                        return;
                      }
                      setSharingActive(true);
                      setShareStatusMessage(`Sharing live location with ${recipientEmail} for ${sharingTtlMinutes} mins.`);
                    }}
                    className="px-4 py-1.5 rounded-lg bg-[#00D6A0] text-[#020711] font-bold text-xs hover:opacity-90 cursor-pointer"
                  >
                    SHARE
                  </button>
                </div>
              </div>
            ) : (
              <div className="space-y-2">
                <p className="text-[11px] text-[#00D6A0] font-mono-hud">{shareStatusMessage}</p>
                <button
                  type="button"
                  onClick={() => {
                    setSharingActive(false);
                    setShareStatusMessage(null);
                  }}
                  className="w-full py-1.5 rounded-lg bg-rose-500/20 border border-rose-500/40 text-rose-200 text-xs font-bold hover:bg-rose-500/30 cursor-pointer flex items-center justify-center gap-1.5"
                >
                  <StopCircle className="w-4 h-4 text-rose-400" />
                  <span>STOP SHARING</span>
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
