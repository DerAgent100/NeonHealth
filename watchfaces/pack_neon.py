"""Core Neon für das HWHD07-Profil bauen. Vorher CoreNeon.java ausführen."""
from io import BytesIO
from pathlib import Path
import re
import sys
from xml.etree import ElementTree

from PIL import Image

build = Path("watchfaces/build")
source = build / "Revision212/CoreNeon"
validation = build / "validation"
validation.mkdir(exist_ok=True)
sys.path[:0] = [str(validation), str(build / "hbf-reference/src")]
from grpc_tools import protoc
from hbf import format as hbf
from hbf.selftest import check

schema = Path.home() / "AppData/Local/Programs/ThemeStudio/resources/resources/watchface-template/template_watch2.proto"
proto = validation / "band.proto"
# Die Größenangaben für nanopb sind keine Felder des Drahtformats.
proto.write_text(re.sub(r"\[\(nanopb\).*?\]", "", schema.read_text("utf-8-sig")), "utf-8")
if protoc.main(["protoc", "-I" + str(validation), "--python_out=" + str(validation), str(proto)]):
    raise RuntimeError("Das installierte Theme-Studio-Schema ließ sich nicht verarbeiten.")
from band_pb2 import TemplateWatch2 as Band


def numbers(value):
    return tuple(map(int, value.split(",")))


def resource(path):
    number = Path(path).stem[-3:]
    assert number != "001" and paths[number] == path
    return number


def layers(parent, target):
    for node in parent.findall("layer"):
        a = node.attrib
        kind = a["draw_type"]
        names = [resource(item) for item in a["res_name"].split(",")]
        value = int(a.get("value_type", 0))
        layer = target.layers.add(index=int(a["index"]), draw_type=Band.LayerDrawType.Value("DRAW_TYPE_" + kind.upper()))
        res = getattr(layer, kind)
        res.res_position.x, res.res_position.y = numbers(a["res_position"])
        res.ambient_mode = Band.NORMAL_ONLY
        if kind == "single_res":
            res.res_name = names[0]
            continue
        res.value_type = value
        if kind == "selected_res" and value in (51, 52) and names[0] == names[1]:
            names.pop(0)
        res.res_name.extend(names)
        if kind == "combined_res":
            assert len(set(names)) == 10
            res.align_type = Band.CENTER
            res.res_default.extend(resource(item) for item in a["res_default"].split(","))
            if a["res_sign"]:
                res.res_sign = resource(a["res_sign"])


paths = {}
images = []
for path in sorted((source / "watchface/res").glob("A100_*")):
    key = path.stem[-3:]
    assert key == f"{len(images)+1:03d}"
    paths[key] = path.name
    with Image.open(path) as image:
        images.append(hbf.Resource(key, image.copy()))

metadata = ElementTree.parse(source / "description.xml")
face = Band(title_en=metadata.findtext("title"), title_cn=metadata.findtext("title-cn"), screen_size="HWHD07")
for section in ElementTree.parse(source / "watchface/watch_face_config.xml").getroot():
    label = Band.ElementLabel.Value("ELEMENT_LABEL_" + section.get("label").upper())
    element = face.elements.add(label=label, is_support_option=False)
    layers(section, element)
    for item in section.findall("container"):
        container = element.containers.add(index=int(item.get("index")), is_support_option=False,
                                           data_type=int(item.get("data_type")), res_preview="")
        r = container.rect
        r.x, r.y, r.width, r.height = numbers(item.get("rect"))
        layers(item, container)


class Encoded:
    def __init__(self, element):
        self.element = element

    def to_bytes(self):
        return self.element.SerializeToString()


assert face.IsInitialized()
payload = hbf.build_payload(images, [Encoded(e) for e in face.elements], face.title_en, face.title_cn)
assert Band.FromString(payload[16:16+int.from_bytes(payload[2:4], "little")]) == face
fields = [layer for element in face.elements for widget in element.containers for layer in widget.layers]
assert not any(layer.HasField("text") for layer in fields)
assert {l.combined_res.value_type for l in fields if l.HasField("combined_res")} == {0, 1, 2, 4, 9, 238}
version = metadata.findtext("version")
spec = hbf.FaceSpec(face.title_en, face.title_cn, "数字运动表盘", "NeonHealth", "NeonHealth", version)
cover = (source / "preview/cover.jpg").read_bytes()
icon = (source / "preview/icon_small.jpg").read_bytes()
dest = Path(f"dist/Core Neon Band8 {version}.hwt")
dest.parent.mkdir(exist_ok=True)
# Keine gesonderte Always-on-Ebene im Projekt.
blank = BytesIO()
Image.new("RGB", (506, 960)).save(blank, "JPEG")
hbf.assemble_hwt(payload, spec, cover, icon, blank.getvalue(), dest)
errors = check(dest)
if errors:
    raise ValueError(errors)
out = Path("shared/src/jvmShared/resources/watchfaces")
out.mkdir(parents=True, exist_ok=True)
(out / "core-neon.bin").write_bytes(payload)
(out / "core-neon.jpg").write_bytes(cover)
print(dest, len(images), "Bilder,", len(payload), "Bytes")
