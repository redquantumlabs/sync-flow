import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';

interface StatusBadgeProps {
  label: string;
  icon: string;
  color: string;
  backgroundColor: string;
}

export function StatusBadge({
  label,
  icon,
  color,
  backgroundColor,
}: StatusBadgeProps) {
  return (
    <View style={[styles.badge, { backgroundColor }]}>
      <Icon name={icon} size={14} color={color} />
      <Text style={[styles.label, { color }]} numberOfLines={1}>
        {label}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-start',
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
    gap: 5,
  },
  label: {
    fontSize: 12,
    fontWeight: '600',
  },
});
