#!/usr/bin/env python3
"""Serveur CORBA Python MaSalle (omniORB / ORB compatible IIOP).

Implementation reelle du skeleton `MaSalleCORBA.RoomService` :

- `checkAvailability(roomId, startDate, endDate)` interroge l'API SOAP MaSalle
  (operation `checkRoomAvailability`) qui applique regles metier, capacite,
  conflits et permissions ; aucune disponibilite fictive n'est renvoyee.
- `getServerStatus()` interroge `GET /api/health` sur le serveur central.

Contrat IDL : `corba/idl/MaSalle.idl`. Generer les squelettes avec :

    omniidl -bpython corba/idl/MaSalle.idl

Puis lancer :

    PYTHONPATH=<chemins omniORB + code genere>
    MASALLE_SOAP_URL=http://IP_VM1:8081/ws/reservation
    MASALLE_REST_URL=http://IP_VM1:8080/api
    python corba/python-server/room_service_server.py \
        -ORBendPoint giop:tcp::2809

Reference objet : `corbaloc::IP_VM1:2809/RoomService`. Reference IOR complete
ecrite dans `MASALLE_CORBA_IOR_FILE` (defaut `MaSalle.ior`). Optionnel :
`MASALLE_CORBA_OMNINAMES` non requis ; corbaloc suffit pour la demonstration.
"""
from __future__ import annotations

import json
import os
import sys
import time
import urllib.error
import urllib.request
from typing import Any

import CORBA  # type: ignore

try:
    # Mapping IDL->Python omniORB : squelettes dans <module>__POA.
    from MaSalleCORBA__POA import RoomService as RoomServicePOA  # type: ignore
except ImportError as exc:  # pragma: no cover
    sys.stderr.write(
        "Modules CORBA Python non generes. Lancer : omniidl -bpython corba/idl/MaSalle.idl\n"
        + str(exc)
        + "\n"
    )
    raise

# SOAP client (zeep) charge paresseusement pour permettre la verification du
# squelette CORBA meme si le backend MaSalle n'est pas encore lance.
_zeep_client = None


def soap_url() -> str:
    return os.environ.get("MASALLE_SOAP_URL", "http://localhost:8081/ws/reservation").rstrip("/")


def rest_url() -> str:
    return os.environ.get("MASALLE_REST_URL", "http://localhost:8080/api").rstrip("/")


def _soap_client():
    global _zeep_client
    if _zeep_client is None:
        from zeep import Client  # type: ignore

        _zeep_client = Client(soap_url() + "?wsdl")
    return _zeep_client


def _normalize_start(value: str) -> str:
    value = (value or "").strip()
    if len(value) == 10:  # date seule YYYY-MM-DD -> debut de journee
        return value + "T00:00:00"
    return value


def _normalize_end(value: str) -> str:
    value = (value or "").strip()
    if len(value) == 10:
        return value + "T23:59:59"
    return value


def _as_dict(value: Any) -> dict[str, Any]:
    if value is None:
        return {}
    if isinstance(value, dict):
        return value
    # zeep (SOAP) stocke les champs dans __values__ (OrderedDict).
    if hasattr(value, "__values__"):
        return dict(getattr(value, "__values__"))
    if hasattr(value, "__dict__"):
        return dict(vars(value))
    return {k: getattr(value, k) for k in dir(value) if not k.startswith("_")}


class RoomServiceImpl(RoomServicePOA):
    """Skeleton Python MaSalleCORBA.RoomService."""

    def checkAvailability(self, roomId: int, startDate: str, endDate: str) -> str:  # noqa: N802
        room_id = int(roomId)
        start = _normalize_start(startDate)
        end = _normalize_end(endDate)
        try:
            result = _soap_client().service.checkRoomAvailability(
                roomId=room_id,
                startDateTime=start,
                endDateTime=end,
            )
            info = _as_dict(result)
            payload = {
                "roomId": info.get("roomId") if info.get("roomId") is not None else room_id,
                "roomName": info.get("roomName"),
                "capacity": info.get("capacity"),
                "available": bool(info.get("available")),
                "message": info.get("message") or "",
                "startDate": start,
                "endDate": end,
                "source": "MaSalle SOAP checkRoomAvailability",
            }
            return json.dumps(payload, ensure_ascii=False)
        except Exception as exc:  # renvoyer une erreur explicite, jamais une fausse dispo
            return json.dumps(
                {
                    "roomId": room_id,
                    "available": False,
                    "error": "Impossible de verifier la disponibilite via le backend MaSalle",
                    "detail": str(exc),
                    "startDate": start,
                    "endDate": end,
                    "source": "MaSalle CORBA server",
                },
                ensure_ascii=False,
            )

    def getServerStatus(self) -> str:  # noqa: N802
        health_url = rest_url()
        if health_url.endswith("/api"):
            health_url = health_url[:-4] + "/api/health"
        elif health_url.endswith("/api/health"):
            pass
        else:
            health_url = health_url + "/health"
        try:
            with urllib.request.urlopen(health_url, timeout=5) as response:
                raw = response.read().decode("utf-8")
                body = json.loads(raw) if raw else {}
                payload = {
                    "service": body.get("service", "MaSalle REST"),
                    "status": body.get("status", "UNKNOWN"),
                    "database": body.get("database"),
                    "time": body.get("time"),
                    "corba": "RoomService actif",
                    "source": health_url,
                }
                return json.dumps(payload, ensure_ascii=False)
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, OSError) as exc:
            return json.dumps(
                {
                    "service": "MaSalle",
                    "status": "DOWN",
                    "corba": "RoomService actif, backend MaSalle injoignable",
                    "error": str(exc),
                    "source": health_url,
                },
                ensure_ascii=False,
            )


def main() -> int:
    orb = CORBA.ORB_init(sys.argv, CORBA.ORB_ID)
    root_poa = orb.resolve_initial_references("RootPOA")
    poa_manager = root_poa._get_the_POAManager()

    servant = RoomServiceImpl()
    object_id = b"RoomService"

    # Le root POA est SYSTEM_ID ; un POA enfant avec USER_ID permet une
    # object key stable. Reference corbaloc : corbaloc::host:2809/MaSallePoa/RoomService
    import PortableServer  # type: ignore

    poa_manager = root_poa._get_the_POAManager()
    poa = root_poa.create_POA(
        "MaSallePoa",
        poa_manager,
        [
            root_poa.create_id_assignment_policy(PortableServer.USER_ID),
            root_poa.create_lifespan_policy(PortableServer.PERSISTENT),
        ],
    )
    poa.activate_object_with_id(object_id, servant)
    try:
        objref = poa.id_to_reference(object_id)
    except Exception:  # pragma: no cover - variations omniORB
        objref = poa.create_reference_with_id(object_id, RoomServicePOA._NP_RepositoryId)

    poa_manager.activate()

    ior = orb.object_to_string(objref)
    ior_file = os.environ.get("MASALLE_CORBA_IOR_FILE", "MaSalle.ior")
    with open(ior_file, "w", encoding="utf-8") as handle:
        handle.write(ior)

    port = os.environ.get("MASALLE_CORBA_PORT", "2809")
    print("MaSalle CORBA RoomService actif", flush=True)
    print("  reference : corbaloc::localhost:" + port + "/%FFMaSallePoa%00RoomService", flush=True)
    print("  IOR file  : " + os.path.abspath(ior_file), flush=True)
    print("  SOAP      : " + soap_url(), flush=True)
    print("  REST      : " + rest_url(), flush=True)
    sys.stdout.flush()

    try:
        orb.run()
    except KeyboardInterrupt:
        print("Arret CORBA propre.", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
