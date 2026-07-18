import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

type Appointment = {
  id: string;
  owner_id: string;
  workshop_id: string;
  status: string;
  starts_at: string;
};

function base64Url(value: Uint8Array | string): string {
  const bytes = typeof value === "string" ? new TextEncoder().encode(value) : value;
  return btoa(String.fromCharCode(...bytes)).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
}

async function googleAccessToken(serviceAccount: { client_email: string; private_key: string; project_id: string }) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const pem = serviceAccount.private_key.replace(/-----[^-]+-----|\s/g, "");
  const key = await crypto.subtle.importKey(
    "pkcs8",
    Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${claims}`));
  const assertion = `${header}.${claims}.${base64Url(new Uint8Array(signature))}`;
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!response.ok) throw new Error(`OAuth failed: ${response.status}`);
  return (await response.json()).access_token as string;
}

Deno.serve(async (request) => {
  if (request.headers.get("x-webhook-secret") !== Deno.env.get("APPOINTMENT_WEBHOOK_SECRET")) {
    return new Response("Unauthorized", { status: 401 });
  }
  const payload = await request.json();
  const appointment: Appointment = payload.record;
  if (!appointment) return new Response("Missing record", { status: 400 });

  const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: members } = await supabase.from("workshop_members").select("user_id").eq("workshop_id", appointment.workshop_id);
  const recipients = [...new Set([appointment.owner_id, ...(members ?? []).map((member) => member.user_id)])];
  const { data: tokens } = await supabase.from("device_tokens").select("token").in("user_id", recipients);
  if (!tokens?.length) return Response.json({ sent: 0 });

  const serviceAccount = JSON.parse(Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON")!);
  const accessToken = await googleAccessToken(serviceAccount);
  const invalid: string[] = [];
  await Promise.all(tokens.map(async ({ token }) => {
    const response = await fetch(`https://fcm.googleapis.com/v1/projects/${serviceAccount.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: {
        token,
        notification: { title: "Appointment update", body: `Your appointment is ${appointment.status}.` },
        data: { appointmentId: appointment.id, status: appointment.status },
        android: { notification: { channel_id: "appointments" } },
      } }),
    });
    if (response.status === 404 || response.status === 400) invalid.push(token);
  }));
  if (invalid.length) await supabase.from("device_tokens").delete().in("token", invalid);
  return Response.json({ sent: tokens.length - invalid.length, removed: invalid.length });
});

