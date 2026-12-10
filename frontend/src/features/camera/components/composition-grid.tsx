/** Rule-of-thirds guide laid over the preview. Purely visual; it is never part of a capture. */
export function CompositionGrid() {
  return (
    <svg
      data-testid="composition-grid"
      className="pointer-events-none absolute inset-0 size-full"
      viewBox="0 0 3 3"
      preserveAspectRatio="none"
      aria-hidden
    >
      {[1, 2].map((n) => (
        <g key={n} stroke="white" strokeOpacity={0.45}>
          <line x1={n} y1={0} x2={n} y2={3} vectorEffect="non-scaling-stroke" />
          <line x1={0} y1={n} x2={3} y2={n} vectorEffect="non-scaling-stroke" />
        </g>
      ))}
    </svg>
  );
}
