// Decorative campus silhouette. The viewBox keeps the skyline proportional.
export function Campus() {
  return (
    <svg aria-hidden="true" viewBox="0 0 640 335" preserveAspectRatio="none" className="absolute inset-x-0 bottom-0 h-[min(24vw,40%)] w-full">
      <defs>
        <linearGradient id="sun" x2="0" y2="1">
          <stop stopColor="#ffe7c3" /><stop offset="1" stopColor="#f89cb2" />
        </linearGradient>
        <pattern id="windows" width="24" height="34" patternUnits="userSpaceOnUse">
          <path d="M6 6h10v18H6z" fill="#969bea" />
          <path d="M6 6h4v18H6z" fill="#c0c2fa" />
        </pattern>
        <g id="tree"><path d="M0 0Q-32-18 0-110Q32-18 0 0" /><path stroke="currentColor" strokeWidth="3" d="M0-42V16" /></g>
      </defs>
      <circle cx="462" cy="118" r="82" fill="url(#sun)" />
      <path fill="#908fea" d="M0 138L80 105 160 152 265 125 344 155 480 130 582 90 640 120V335H0Z" />
      <path fill="#706eda" d="M0 154L120 132 178 171 304 140 464 180 640 135V335H0Z" />
      <path fill="#393d94" d="M0 165H640V290H0Z" />
      <path fill="url(#windows)" d="M0 175H640V277H0Z" />
      <path fill="#242866" d="M173 153L320 80 467 153V287H173Z" />
      <path fill="#c4c3ff" d="M320 74L478 151H162ZM165 157H475V166H165Z" />
      <path fill="#6869c9" d="M320 88L424 140H216Z" />
      <circle cx="320" cy="119" r="13" fill="#ffe0b7" />
      <path stroke="#353782" strokeWidth="2" fill="none" d="M320 109V119L326 123" />
      <path stroke="#c4c3ff" strokeWidth="3" d="M320 80V22" />
      <path fill="#ffb298" d="M322 22L367 30 322 43Z" />
      {[188,234,280,344,390,436].map(x => <g key={x} transform={`translate(${x} 166)`}>
        <path d="M0 0H16L18 109H-2Z" fill="#b2b2f5" />
        <path d="M10 0H16L18 109H11Z" fill="#797ad3" />
        <path d="M-3 0H19V7H-3ZM-3 102H19V109H-3Z" fill="#dcdaff" />
      </g>)}
      <path fill="#ffc699" d="M304 275V229A16 16 0 0 1 336 229V275Z" />
      <path fill="#191d55" d="M0 275H640V335H0Z" />
      {[0,1,2,3].map(i => <path key={i} fill="#797ad3" d={`M${157-i*12} ${275+i*9}h${326+i*24}v5H${157-i*12}Z`} />)}
      <g fill="#252762" color="#252762">
        {[34,98,141,505,546,612].map((x,i) => <use key={x} href="#tree" transform={`translate(${x} 278) scale(${i%2 ? 1.15 : 1.45})`} />)}
      </g>
      <path fill="#151944" d="M0 260Q60 220 135 284L242 335H0ZM640 249Q590 228 520 285L409 335H640Z" />
    </svg>
  )
}
