export function Plane() {
  return (
    <svg viewBox="0 0 760 320" className="jet" aria-hidden="true">
      <defs>
        <linearGradient id="fuse" x2="0" y2="1">
          <stop stopColor="white" />
          <stop offset=".34" stopColor="#f6fbff" />
          <stop offset=".62" stopColor="#b6d8f6" />
          <stop offset=".85" stopColor="#779ac9" />
          <stop offset="1" stopColor="#4566a8" />
        </linearGradient>
        <linearGradient id="wing" x2="0.25" y2="1">
          <stop stopColor="#628bca" />
          <stop offset=".7" stopColor="#d8edff" />
          <stop offset="1" stopColor="white" />
        </linearGradient>
        <linearGradient id="blue" x2=".3" y2="1">
          <stop stopColor="#52e4ea" />
          <stop offset=".5" stopColor="#267bed" />
          <stop offset="1" stopColor="#16378f" />
        </linearGradient>
      </defs>
      <g transform="rotate(-12 380 160)">
        <path fill="url(#wing)" d="M320 140L208 30l25 1 191 110z" />
        <path fill="url(#blue)" d="M109 135L75 37l17-2q18 0 25 12l77 96z" />
        <path fill="white" d="M113 75l21 16-20-4 3 15-14-23 3-15z" />
        <path
          fill="url(#fuse)"
          d="M55 132 Q133 129 238 125L581 125Q619 125 641 145Q669 156 667 166Q660 187 581 193L282 190Q169 184 65 146Z"
        />
        <path
          fill="#3168ce"
          d="M58 140Q161 178 261 181L586 185Q630 184 656 176Q634 193 566 194L274 191Q180 186 65 146Z"
        />
        <path fill="#1b3866" d="M601 138l21 1 15 10-20 1zM587 138h10l13 12h-22z" />
        {Array.from({ length: 41 }, (_, i) => (
          <rect key={i} x={172 + i * 9.5} y="149" width="4.5" height="6.7" rx="2" fill="#244170" />
        ))}
        {[154, 322, 565].map((x) => (
          <rect x={x} key={x} y="139" width="11" height="30" rx="3" stroke="#769bc5" fill="none" />
        ))}
        <text x="424" y="145" fontSize="14" fill="#1b4381" fontWeight="900" letterSpacing="2">
          AERONEXUS
        </text>
        <path fill="url(#wing)" d="M157 150L43 180l-22-3 87-35z" />
        <path fill="#6889b7" d="M317 169L125 263l22 3 269-94z" />
        <path fill="url(#wing)" d="M307 161L137 249l-35-21 18 35 36-2 255-94z" />
        <path fill="#2680e7" d="M137 249l-35-21 18 35z" />
        <path fill="#668dc8" d="M298 192l66-12 14 23-50 10z" />
        <path fill="url(#blue)" d="M309 209q6-19 66-15 15 3 14 27-4 21-18 20l-54-9z" />
        <ellipse cx="377" cy="217" rx="14" ry="23" fill="#eaf7ff" />
        <ellipse cx="379" cy="217" rx="10" ry="19" fill="#173366" />
        <ellipse cx="378" cy="217" rx="3" ry="5" fill="#85afe7" />
      </g>
    </svg>
  );
}
