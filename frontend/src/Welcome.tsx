import {Professor} from "./Professor";
import {useMoriarty} from "./Moriarty";
import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { ArrowLeft, ArrowRight, Bookmark, Heart, Plus } from "lucide-react";
import { notify, request, client } from "./api";
import atlas from "./art/star-atlas.webp";
import lily from "./art/lantern-hall.webp";
import gallery from "./art/living-gallery.webp";
import "./welcome.css";

import nook from "./art/reading-nook.webp";
import ribbon from "./art/silk-bookmark.webp";
import bridge from "./art/wisteria-bridge.webp";

import scene0 from "./art/desktop/lantern-hall.webp";
import scene1 from "./art/desktop/reading-nook.webp";
import scene2 from "./art/desktop/silk-bookmark.webp";
import scene3 from "./art/desktop/star-atlas.webp";
import scene4 from "./art/desktop/wisteria-bridge.webp";
import scene5 from "./art/desktop/living-gallery.webp";

const desktopArt = [scene0, scene1, scene2, scene3, scene4, scene5];
const edition = 2;
const artwork = [lily, nook, ribbon, atlas, bridge, gallery];
const scenes = [
  [
    "Welcome",
    "Every page leaves a trail",
    "Keep your manga, webtoons and novels together. Glypharyn remembers where each story left you.",
  ],
  [
    "My Library",
    "Give a story a home",
    "Add a title from Discover or bring a list to the Import Center. Gather stories into collections, bookmark them for later or mark a favourite.",
  ],
  [
    "Chapter Manager",
    "Keep your place",
    "Save your chapter or use Fix a mistake to correct it without adding activity. Choose Rereading from the compass, or start a separate reread to keep your original place. Completed marks your own finish. Finished describes publication. Dropped pauses progress and title alerts.",
  ],
  [
    "Discover",
    "Follow a new thread",
    "Browse Trending or search the catalogues. Open a reader link when available. Only titles you add join your library. Ratings and favourites guide For You.",
  ],
  [
    "Lily · Optional",
    "A note from Lily",
    "“I’ll keep your place.” If Telegram is available, link Lily in Settings to browse your library, record progress, find recommendations and choose chapter alerts.",
  ],
  [
    "Your space",
    "The next page is yours",
    "Choose a theme in Settings, manage your account and pick your alerts. Gmail and Telegram updates are optional. Export your library from Backup & Restore.",
  ],
];
export default function Welcome({
  start,
  name,
  replay,
  close,
}: {
  start: number;
  name: string;
  replay: boolean;
  close: () => void;
}) {
  const includeProfessor=!!useMoriarty()?.guide;
  const [extra,interlude]=useState(false),[demo,tryDemo]=useState(false);
  const professor=includeProfessor&&extra;
  const [step, set] = useState(start);
  const [added, add] = useState(false),
    [chapter, read] = useState(12);
  const ref = useRef<HTMLDialogElement>(null);
  const queue = useRef(Promise.resolve());
  const navigate = useNavigate();
  useEffect(() => {
    const el = ref.current!;
    el.showModal();
    return () => el.close();
  }, []);
  useEffect(() => {
    ref.current?.scrollTo(0, 0);
  }, [step]);
  const last = step === scenes.length - 1;
  const [label, title, copy] = professor?["Moriarty · Optional","Meet the Professor","Ask Moriarty about a story or narrow down your next read. Try a sample question, then find his emblem beside Search."]:scenes[step];
  function move(delta:number){
    if(professor){interlude(false);if(delta>0)go(5);return}
    if(includeProfessor&&((step===4&&delta===1)||(step===5&&delta===-1))){
      set(4);interlude(true);return;
    }
    go(step+delta,true)
  }
  const position=step+(professor||includeProfessor&&step===5?1:0);
  const total=scenes.length+Number(includeProfessor);
  function go(next: number, open = false) {
    const end = next === scenes.length;
    if (!replay) {
      queue.current = queue.current.then(async () => {
        try {
          await request("me/welcome", "PUT", { step: next, edition });
          client.setQueryData(["me"], (me: any) =>
            me ? { ...me, welcome_step: next } : me,
          );
        } catch {
          if (end)
            notify(
              "Your tour preference couldn’t be saved. It may appear again next time.",
            );
        }
      });
    }
    if (end) {
      close();
      if (open && !replay) navigate("/library");
    } else set(next);
  }
  return (
    <dialog
      className="atlas"
      ref={ref}
      aria-labelledby="atlasTitle"
      onCancel={(ev) => {
        ev.preventDefault();
        go(scenes.length);
      }}
      onKeyDown={(ev) => {
        ev.stopPropagation();
        if (ev.key === "ArrowRight" && !last) move(1);
        if (ev.key === "ArrowLeft" && step > 0) move(-1);
      }}
    >
      <div className="atlasFrame" data-scene={step}>
        {professor?<div className="atlasDetective atlasSky"><Professor portrait/></div>:<picture key={step} className="atlasArt">
          <source media="(min-width: 721px)" srcSet={desktopArt[step]} />
          <img
            className="atlasSky"
            alt=""
            src={artwork[step]}
            style={{objectPosition:[77,75,60,82,72,35][step]+"% center"}}
            onError={(e) => {
              const source = e.currentTarget.parentElement?.querySelector("source[srcset]");
              if (source) {
                source.removeAttribute("srcset");
                return;
              }
              e.currentTarget.hidden = true;
            }}
          />
        </picture>}
        <div className="atlasTop">
          <strong>
            <img alt="" src="/glyph.svg" width="34" height="34" />
            Glypharyn
          </strong>
          <button onClick={() => go(scenes.length)}>
            {replay ? "Close" : "Skip"}
          </button>
        </div>
        <div
          className="atlasCopy"
          key={"copy" + position}
          aria-live="polite"
          aria-atomic="true"
        >
          <span>
            {label}
            {step === 0 && name ? ", " + name : ""}
          </span>
          <h2 id="atlasTitle">{title}</h2>
          <p>{copy}</p>
          {professor&&<>
            <button className="atlasTry" onClick={()=>tryDemo(!demo)} aria-expanded={demo}>What should I read next?</button>
            {demo&&<small>“You enjoyed Aster Tide. Try The Salt Archive for another mystery at sea.” · Sample only</small>}
          </>}
          {step === 1 && (
            <button
              className="atlasTry"
              aria-pressed={added}
              onClick={() => add(!added)}
            >
              {added ? <Bookmark fill="currentColor" /> : <Plus />}
              {added
                ? "Aster Tide · Weekend reads"
                : "Add Aster Tide to Weekend reads"}
            </button>
          )}
          {step === 2 && (
            <button
              className="atlasTry"
              onClick={() => read(chapter >= 15 ? 12 : chapter + 1)}
            >
              Aster Tide · Ch. {chapter}　{chapter >= 15 ? "Reset" : "+1"}
            </button>
          )}
          {(step === 1 || step === 2) && (
            <small>Try it here · This example stays out of your library.</small>
          )}
          {step === 3 && (
            <div className="atlasExample">
              <Heart fill="currentColor" /> Aster Tide <ArrowRight /> More sea
              adventures
            </div>
          )}
        </div>
        <div className="atlasControls">
          <button
            disabled={step === 0}
            onClick={() => move(-1)}
            aria-label="Back"
          >
            <ArrowLeft />
          </button>
          <div
            className="atlasDots"
            aria-label={"Step " + (position + 1) + " of " + total}
            role="img"
          >
            {Array.from({length:total},(_,i) => (
              <i key={i} data-lit={position === i} />
            ))}
          </div>
          <button className="atlasNext" onClick={() => move(1)}>
            {last ? (replay ? "Done" : "Open my library") : "Next"}{" "}
            <ArrowRight />
          </button>
        </div>
      </div>
    </dialog>
  );
}
