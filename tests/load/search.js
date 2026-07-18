import http from "k6/http";
import { check } from "k6";

export const options = {
  scenarios: {
    discovery_peak: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 1000 },
        { duration: "5m", target: 10000 },
        { duration: "10m", target: 10000 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "30s",
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<500"],
    http_req_failed: ["rate<0.01"],
  },
};

const url = __ENV.SUPABASE_URL;
const key = __ENV.SUPABASE_PUBLISHABLE_KEY;

export default function () {
  const response = http.post(
    `${url}/rest/v1/rpc/search_workshops`,
    JSON.stringify({
      p_lat: 30.0444,
      p_lng: 31.2357,
      p_radius_m: 25000,
      p_specialty_ids: [],
      p_limit: 20,
      p_offset: 0,
    }),
    { headers: { apikey: key, "Content-Type": "application/json" } },
  );
  check(response, { "search succeeds": (result) => result.status === 200 });
}

