#!/usr/bin/env python3
"""
Fabrique un « pack » de données hors ligne pour Masar à partir d'un extrait OpenStreetMap (.osm.pbf / .osm).

Contenu (JSON compressé gzip) :
  - pois : [catégorie, lat, lon, nom, {étiquettes utiles}] pour parkings, stations, grandes surfaces,
    boulangeries, pharmacies, hôpitaux, mosquées, aires de repos, cafés/restaurants, distributeurs,
    bornes de recharge, toilettes ;
  - cameras : [lat, lon] des radars (servent uniquement à construire des zones radar, jamais affichés) ;
  - parkingZones : zones de stationnement en rue avec tarif indicatif (Paris : arrondissements → zone 1 / 2).

Usage : build_pack.py <extrait.osm.pbf> <sortie.json.gz> <identifiant-région> [tarifs.json]
"""
import gzip
import json
import sys
from datetime import datetime, timezone

import osmium

KEEP_TAGS = (
    "name", "brand", "operator", "opening_hours", "fee", "charge", "capacity", "maxheight", "parking",
    "emergency", "wheelchair", "addr:housenumber", "addr:street", "addr:city", "socket:type2",
)
COORD_DIGITS = 5
MAX_ZONE_POINTS = 400
PRIVATE_ACCESS = {"private", "no", "permit", "residents", "delivery", "employees"}
STREET_PARKING = {"street_side", "lane", "on_kerb", "half_on_kerb", "shoulder"}


def category(tags):
    """Même découpage que PoiCategory dans l'appli."""
    amenity = tags.get("amenity")
    shop = tags.get("shop")
    highway = tags.get("highway")
    if amenity == "parking":
        # Seuls les parkings utilisables par un visiteur : pas les privés ni les places le long des rues
        # (des dizaines de milliers en Île-de-France, couvertes par les zones de stationnement).
        if tags.get("access") in PRIVATE_ACCESS or tags.get("parking") in STREET_PARKING:
            return None
        return "PARKING"
    if amenity == "fuel":
        return "FUEL"
    if shop == "supermarket":
        return "SUPERMARKET"
    if shop == "bakery":
        return "BAKERY"
    if amenity == "pharmacy":
        return "PHARMACY"
    if amenity == "hospital":
        return "HOSPITAL"
    if amenity == "place_of_worship" and tags.get("religion") == "muslim":
        return "MOSQUE"
    if highway in ("rest_area", "services"):
        return "REST_AREA"
    if amenity in ("cafe", "restaurant", "fast_food"):
        return "FOOD"
    if amenity == "atm":
        return "ATM"
    if amenity == "charging_station":
        return "CHARGING"
    if amenity == "toilets":
        return "TOILETS"
    return None


def kept(tags):
    return {k: tags[k] for k in KEEP_TAGS if k in tags}


class Collector(osmium.SimpleHandler):
    def __init__(self, zone_refs):
        super().__init__()
        self.pois = []
        self.cameras = []
        self.zones = []
        self.zone_refs = zone_refs

    def _add(self, tags, lat, lon):
        cat = category(tags)
        if cat is None:
            return
        self.pois.append([cat, round(lat, COORD_DIGITS), round(lon, COORD_DIGITS), tags.get("name") or "", kept(tags)])

    def node(self, n):
        if not n.location.valid():
            return
        tags = {t.k: t.v for t in n.tags}
        if tags.get("highway") == "speed_camera":
            self.cameras.append([round(n.location.lat, COORD_DIGITS), round(n.location.lon, COORD_DIGITS)])
            return
        self._add(tags, n.location.lat, n.location.lon)

    def way(self, w):
        tags = {t.k: t.v for t in w.tags}
        if category(tags) is None:
            return
        points = [(nd.lat, nd.lon) for nd in w.nodes if nd.location.valid()]
        if not points:
            return
        lat = sum(p[0] for p in points) / len(points)
        lon = sum(p[1] for p in points) / len(points)
        self._add(tags, lat, lon)

    def area(self, a):
        # Zones de stationnement en rue : limites administratives connues (arrondissements de Paris).
        tags = {t.k: t.v for t in a.tags}
        ref = tags.get("ref:INSEE")
        if not a.from_way() and ref in self.zone_refs and tags.get("boundary") == "administrative":
            for outer in a.outer_rings():
                ring = [(round(n.lat, COORD_DIGITS), round(n.lon, COORD_DIGITS)) for n in outer if n.location.valid()]
                if len(ring) < 3:
                    continue
                step = max(1, len(ring) // MAX_ZONE_POINTS)
                simplified = ring[::step]
                if simplified[0] != simplified[-1]:
                    simplified.append(simplified[0])
                zone, price, city = self.zone_refs[ref]
                self.zones.append({
                    "city": city, "zone": zone, "eurosPerHour": price,
                    "name": tags.get("name", ref), "ring": [[p[0], p[1]] for p in simplified],
                })


def zone_refs_from(tariffs):
    refs = {}
    for city, conf in tariffs.items():
        if city.startswith("_"):
            continue
        for zone, zconf in conf["zones"].items():
            for ref in zconf["arrondissements"]:
                refs[ref] = (zone, zconf["eurosPerHour"], city)
    return refs


def main():
    if len(sys.argv) < 4:
        print(__doc__)
        sys.exit(2)
    source, output, region = sys.argv[1], sys.argv[2], sys.argv[3]
    tariffs = {}
    if len(sys.argv) > 4:
        with open(sys.argv[4], encoding="utf-8") as f:
            tariffs = json.load(f)
    collector = Collector(zone_refs_from(tariffs))
    collector.apply_file(source, locations=True)
    lats = [p[1] for p in collector.pois] + [c[0] for c in collector.cameras]
    lons = [p[2] for p in collector.pois] + [c[1] for c in collector.cameras]
    pack = {
        "version": 1,
        "region": region,
        "generated": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "bbox": [min(lats), min(lons), max(lats), max(lons)] if lats else None,
        "pois": collector.pois,
        "cameras": collector.cameras,
        "parkingZones": collector.zones,
    }
    with gzip.open(output, "wt", encoding="utf-8") as f:
        json.dump(pack, f, ensure_ascii=False, separators=(",", ":"))
    counts = {}
    for p in collector.pois:
        counts[p[0]] = counts.get(p[0], 0) + 1
    print(f"{region}: {len(collector.pois)} lieux {counts}, {len(collector.cameras)} radars, {len(collector.zones)} zones")


if __name__ == "__main__":
    main()
