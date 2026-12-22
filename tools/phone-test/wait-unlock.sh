for i in $(seq 1 360); do
  if ! adb -s 192.168.1.5:36895 shell dumpsys window | grep -q 'isKeyguardShowing=true'; then echo "unlocked after ~$((i*5))s"; exit 0; fi
  sleep 5
done
echo "still locked after 30 min"; exit 1
