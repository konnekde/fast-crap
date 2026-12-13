export function Badges({ names }) {
  return (
    <div>
      {names.length > 0 && names.map((name) => <span key={name}>{name}</span>)}
    </div>
  );
}
